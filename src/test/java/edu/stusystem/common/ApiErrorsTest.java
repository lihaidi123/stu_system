package edu.stusystem.common;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApiErrorsTest {
    @RestController
    static class UnexpectedFailureController {
        @GetMapping("/test/unexpected-failure")
        Object fail() {
            throw new IllegalStateException("password_hash=synthetic-secret; SQL=SELECT * FROM private_table");
        }
    }

    @RestController
    static class RequestContractController {
        @GetMapping("/test/required-parameter")
        Object required(@RequestParam long count) { return Map.of("count", count); }

        @GetMapping("/test/type-mismatch/{id}")
        Object typeMismatch(@PathVariable long id) { return Map.of("id", id); }

        @PostMapping("/test/malformed-json")
        Object malformedJson(@RequestBody Map<String, Object> body) { return body; }

        @GetMapping("/test/get-only")
        Object getOnly() { return Map.of("ok", true); }

        @PostMapping(value = "/test/json-only", consumes = MediaType.APPLICATION_JSON_VALUE)
        Object jsonOnly(@RequestBody Map<String, Object> body) { return body; }

        @GetMapping("/test/missing-resource")
        Object missingResource() throws NoResourceFoundException {
            throw new NoResourceFoundException(HttpMethod.GET, "missing-resource", "test");
        }
    }

    @Test
    void frameworkUploadLimitUsesStablePayloadTooLargeResponse() {
        var response=new ApiErrors().uploadTooLarge(new MaxUploadSizeExceededException(10L*1024*1024));

        assertEquals(HttpStatusCode.valueOf(413),response.getStatusCode());
        assertEquals("FILE_TOO_LARGE",((java.util.Map<?,?>)response.getBody()).get("code"));
    }

    @Test
    void unexpectedHttpFailureReturnsStableRedactedResponse() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new UnexpectedFailureController())
                .setControllerAdvice(new ApiErrors()).build();

        var response = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/test/unexpected-failure"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isInternalServerError())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.success").value(false))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.message").value("服务暂时不可用"))
                .andReturn().getResponse().getContentAsString();

        org.junit.jupiter.api.Assertions.assertFalse(response.contains("password_hash"));
        org.junit.jupiter.api.Assertions.assertFalse(response.contains("private_table"));
    }

    @Test
    void missingRequiredQueryParameterReturnsStableClientError() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new RequestContractController())
                .setControllerAdvice(new ApiErrors()).build();

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/test/required-parameter"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.message").value("请求参数不符合要求"));
    }

    @Test
    void invalidPathParameterTypeReturnsStableClientError() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new RequestContractController())
                .setControllerAdvice(new ApiErrors()).build();

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/test/type-mismatch/not-a-number"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.message").value("请求参数不符合要求"));
    }

    @Test
    void malformedJsonBodyReturnsStableClientError() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new RequestContractController())
                .setControllerAdvice(new ApiErrors()).build();

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/test/malformed-json")
                        .contentType("application/json").content("{broken"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.message").value("请求参数不符合要求"));
    }

    @Test
    void missingResourceReturnsStableNotFoundResponse() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new RequestContractController())
                .setControllerAdvice(new ApiErrors()).build();

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/test/missing-resource"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isNotFound())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.message").value("资源不存在"));
    }

    @Test
    void unsupportedHttpMethodReturnsStableMethodNotAllowedResponse() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new RequestContractController())
                .setControllerAdvice(new ApiErrors()).build();

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/test/get-only"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isMethodNotAllowed())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code").value("METHOD_NOT_ALLOWED"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.message").value("请求方法不受支持"));
    }

    @Test
    void unsupportedContentTypeReturnsStableUnsupportedMediaTypeResponse() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new RequestContractController())
                .setControllerAdvice(new ApiErrors()).build();

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/test/json-only")
                        .contentType(MediaType.TEXT_PLAIN).content("payload"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnsupportedMediaType())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.message").value("请求内容类型不受支持"));
    }
}
