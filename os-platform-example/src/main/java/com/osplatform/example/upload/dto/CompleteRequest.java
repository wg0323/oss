package com.osplatform.example.upload.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 完成分片上传请求。
 *
 * @author os-platform
 */
@Data
public class CompleteRequest {

    @NotEmpty(message = "parts 不能为空")
    @Size(max = 10000, message = "分片数不能超过 10000")
    @Valid
    private List<PartETagRequest> parts;
}
