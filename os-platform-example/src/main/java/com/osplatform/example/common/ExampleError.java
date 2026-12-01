package com.osplatform.example.common;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.ToString;

/**
 * 示例错误响应：code/message/requestId 供页面直接展示排障。
 *
 * @author os-platform
 */
@Getter
@ToString
@AllArgsConstructor
public class ExampleError {

    private final int code;

    private final String message;

    private final String requestId;
}
