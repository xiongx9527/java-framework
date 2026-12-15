package com.xiongx9527.fw.plus.ai.base.model;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 类型化响应格式：对齐 LangChain4j 1.x {@code ResponseFormat}。
 *
 * <p>{@link #toWireMap()} 产出通用报文形状，adapter 按需翻译到具体厂商协议；
 * base 不解释 {@code schema} 内容。原 {@code LlmRequest.Builder.responseFormat(Map)} 保留，
 * 本类型只是提供类型化入口，二者最终都落到同一个 {@code Map}。</p>
 */
public final class ResponseFormat {

    public enum Type {
        TEXT, JSON_OBJECT, JSON_SCHEMA
    }

    private final Type type;

    private final Object schema;

    private ResponseFormat(Type type, Object schema) {
        this.type = type;
        this.schema = schema;
    }

    public static ResponseFormat text() {
        return new ResponseFormat(Type.TEXT, null);
    }

    /** 要求返回 JSON 对象（对应 {@code {"type":"json_object"}}）。 */
    public static ResponseFormat json() {
        return new ResponseFormat(Type.JSON_OBJECT, null);
    }

    /** 按 JSON Schema 约束返回；{@code schema} 可为 JSON 文本字符串或已解析的 Map。 */
    public static ResponseFormat json(String schema) {
        return new ResponseFormat(Type.JSON_SCHEMA, schema);
    }

    /** 按 JSON Schema 约束返回，使用结构化 schema。 */
    public static ResponseFormat json(Map<String, Object> schema) {
        return new ResponseFormat(Type.JSON_SCHEMA, schema);
    }

    public Type getType() {
        return type;
    }

    /** JSON Schema 约束（仅 {@link Type#JSON_SCHEMA} 时非空）。 */
    public Object getSchema() {
        return schema;
    }

    /** 产出通用响应格式报文。 */
    public Map<String, Object> toWireMap() {
        Map<String, Object> wire = new LinkedHashMap<String, Object>();
        switch (type) {
            case JSON_OBJECT:
                wire.put("type", "json_object");
                break;
            case JSON_SCHEMA:
                Map<String, Object> schemaWrapper = new LinkedHashMap<String, Object>();
                schemaWrapper.put("schema", schema);
                wire.put("type", "json_schema");
                wire.put("json_schema", schemaWrapper);
                break;
            default:
                wire.put("type", "text");
                break;
        }
        return wire;
    }
}
