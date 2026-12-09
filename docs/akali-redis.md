# Akali Redis 分布式扩展

Akali 原生是进程内的降级/热点检测框架：限流计数与热点缓存都保存在单个 JVM 中。本扩展把这两部分切换到 Redis，使限流配额与热点数据在多个实例之间共享，同时保留 Akali 原有的 `@AkaliFallback` / `@AkaliHot` 使用方式。

实现位于 `fw-plus-boot/fw-plus-boot-project/fw-plus-boot-autoconfigure/src/main/java/com/xiongx9527/fw/plus/boot/autoconfigure/akali/redis/`。

## 依赖

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-redis</artifactId>
</dependency>
<dependency>
    <groupId>com.yomahub</groupId>
    <artifactId>akali</artifactId>
</dependency>
```

`fw-plus-boot-autoconfigure` 已声明这两个可选依赖，版本由 `fw-plus-boot-dependencies` BOM 管理（Akali 当前为 `2.0.0`）。只要应用classpath 中同时存在 Akali 与 `RedisConnectionFactory`，自动配置即生效。

## 配置项

前缀：`fw.plus.akali.redis`

| 配置项 | 说明 | 默认值 |
| --- | --- | --- |
| `enabled` | 是否启用 Redis 扩展；设为 `false` 时回退到 Akali 原生进程内实现 | `true` |
| `key-prefix` | 所有 Redis key 的前缀，多应用共用同一 Redis 时应区分 | `fw:akali:` |
| `fail-open` | Redis 访问异常时的策略：`true` 放行请求，`false` 拒绝请求 | `true` |
| `concurrency-ttl-seconds` | 并发维度计数 key 的过期秒数，防止实例崩溃后计数残留 | `30` |
| `hot-lock-wait-millis` | 热点未命中且单飞锁被其它实例持有时，等待缓存回填的最长毫秒数；超时后直接执行原方法 | `2000` |
| `hot-lock-ttl-seconds` | 热点缓存单飞锁的过期秒数 | `5` |
| `default-hot-cache-seconds` | 注解未指定 `cacheSeconds`、Akali 自身也未配置时的缺省缓存秒数 | `60` |

示例：

```yaml
spring:
  redis:
    host: 127.0.0.1
    port: 6379
    password: ${REDIS_PASSWORD}

fw:
  plus:
    akali:
      redis:
        enabled: true
        key-prefix: myapp:akali:
        fail-open: true
        concurrency-ttl-seconds: 30
        hot-lock-wait-millis: 2000
        hot-lock-ttl-seconds: 5
        default-hot-cache-seconds: 60
```

## 使用示例

### 分布式降级限流

```java
import com.yomahub.akali.annotation.AkaliFallback;
import com.yomahub.akali.enums.FlowGradeEnum;
import org.springframework.stereotype.Service;

@Service
public class QueryService {

    /** 所有实例共享「每秒最多 100 次」的配额。 */
    @AkaliFallback(grade = FlowGradeEnum.FLOW_GRADE_QPS, count = 100)
    public String query(String id) {
        return remoteQuery(id);
    }

    /** 方法名 + Fallback，参数与原方法一致。 */
    public String queryFallback(String id) {
        return "fallback:" + id;
    }
}
```

并发维度（同时运行的线程数）改为 `FLOW_GRADE_THREAD`，语义相同，计数由 Redis 共享：

```java
@AkaliFallback(grade = FlowGradeEnum.FLOW_GRADE_THREAD, count = 50)
public String callExternal() { ... }
```

### 分布式热点缓存

```java
import com.yomahub.akali.annotation.AkaliHot;
import com.yomahub.akali.enums.FlowGradeEnum;
import org.springframework.stereotype.Service;

@Service
public class SkuService {

    /**
     * 同一 skuCode 在 5 秒内超过 50 次调用即提为热点；
     * 热点期间返回 Redis 中缓存的结果，缓存 30 秒。
     */
    @AkaliHot(grade = FlowGradeEnum.FLOW_GRADE_QPS,
              count = 50,
              duration = 5,
              cacheSeconds = 30)
    public SkuInfo getSkuInfo(String skuCode) {
        return loadFromDb(skuCode);
    }
}
```

`FLOW_GRADE_THREAD` 同样适用。热点判定与缓存都走 Redis：多实例共享「是否热点」的结论，缓存未命中时通过 SETNX 单飞，只放一个实例回源，其余实例短暂等待后读取缓存。

## Redis key 说明

| key 形态 | 用途 |
| --- | --- |
| `{prefix}limiter:{资源标识}:w` | QPS 滑动窗口计数（ZSET） |
| `{prefix}limiter:{资源标识}:c` | 并发维度计数（带 TTL） |
| `{prefix}hot:{资源标识}` | 热点结果缓存（带 TTL） |
| `{prefix}hotlock:{资源标识}` | 热点缓存单飞锁 |

资源标识对 `@AkaliHot` 是「资源名#参数哈希」，对 `@AkaliFallback` 是资源名（Akali 不传 hotKey，按资源维度计数）。排查时可用 `SCAN {prefix}*` 查看。

## 注意事项

- 被 `@AkaliHot` / `@AkaliFallback` 标注的类必须注册为 Spring bean，这是 Akali 自身的限制。
- 同一方法同时标注两个注解时，Akali 只处理 `@AkaliHot`。
- 本扩展通过反射替换 Akali 内部的 limiter 与 resolver（Akali 未提供公开替换点）。升级 Akali 版本时需核对 `AkaliRedisResolverInitializer` 与 `RedisAkaliMethodResolver` 中反射访问的内部字段是否仍然有效；反射失败会记录日志并保留 Akali 原生实现，不会阻断启动。
- Redis 故障时默认放行业务请求（`fail-open=true`）。生产环境建议对相关日志与 Redis 可用性做监控；需要严格限流时设为 `false`。
- 关闭扩展：`fw.plus.akali.redis.enabled=false`，或移除 `RedisConnectionFactory`（条件装配自动不生效）。
