package com.osplatform.example.upload.controller;

import com.osplatform.client.exception.OsClientException;
import com.osplatform.example.upload.service.ExampleUploadService;
import com.osplatform.example.upload.vo.UploadView;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 示例接口契约：请求校验、平台异常映射与 abort 返回。
 *
 * @author os-platform
 */
@WebMvcTest(ExampleUploadController.class)
@TestPropertySource(properties = {
        "os.example.platform-endpoint=http://127.0.0.1:8080",
        "os.example.app-key=test-key",
        "os.example.app-secret=test-secret"
})
class ExampleUploadControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ExampleUploadService uploadService;

    @Test
    void createReturnsUploadView() throws Exception {
        UploadView view = new UploadView();
        view.setChannel(UploadView.CHANNEL_SIMPLE);
        view.setFileId("file-1");
        when(uploadService.create(any())).thenReturn(view);

        mockMvc.perform(post("/example/uploads")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fileName\":\"a.bin\",\"size\":100,\"contentType\":\"text/plain\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channel").value("SIMPLE"))
                .andExpect(jsonPath("$.fileId").value("file-1"));
    }

    @Test
    void createRejectsMissingFileName() throws Exception {
        mockMvc.perform(post("/example/uploads")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"size\":100,\"contentType\":\"text/plain\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40005));
    }

    @Test
    void osClientErrorMapsBusinessCodeAndStatus() throws Exception {
        when(uploadService.config()).thenThrow(
                new OsClientException(40401, 404, "req-x", "文件不存在", null));

        mockMvc.perform(get("/example/config"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40401))
                .andExpect(jsonPath("$.message").value("文件不存在"))
                .andExpect(jsonPath("$.requestId").value("req-x"));
    }

    @Test
    void networkErrorMapsToBadGateway() throws Exception {
        when(uploadService.config()).thenThrow(
                new OsClientException(-1, 0, null, "调用平台失败", null));

        mockMvc.perform(get("/example/config"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value(-1));
    }

    @Test
    void overlongFileIdIsRejected() throws Exception {
        String fileId = "0123456789012345678901234567890123456";

        mockMvc.perform(post("/example/uploads/" + fileId + "/confirm"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40005));
    }

    @Test
    void abortReturnsAbortedStatus() throws Exception {
        mockMvc.perform(post("/example/uploads/file-1/abort"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ABORTED"));
    }

    @Test
    void missingStaticResourceReturnsNotFound() throws Exception {
        mockMvc.perform(get("/favicon.ico"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }
}
