package com.vks.wsdl.project.generator.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;

@SpringBootTest
@AutoConfigureMockMvc
class WsdlCodegenControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Test
	void syncMultipartReturnsZip() throws Exception {
		ClassPathResource wsdl = new ClassPathResource("sample.wsdl");
		MockMultipartFile file = new MockMultipartFile("file", "sample.wsdl", "text/xml", wsdl.getInputStream());
		byte[] body = mockMvc.perform(multipart("/api/v1/wsdl/generate").file(file))
			.andExpect(status().isOk())
			.andExpect(header().string("Content-Type", "application/zip"))
			.andReturn()
			.getResponse()
			.getContentAsByteArray();
		assertThat(body).isNotEmpty();
	}

	@Test
	void asyncJobReturnsZipWhenComplete() throws Exception {
		ClassPathResource wsdl = new ClassPathResource("sample.wsdl");
		MockMultipartFile file = new MockMultipartFile("file", "sample.wsdl", "text/xml", wsdl.getInputStream());
		String json = mockMvc.perform(multipart("/api/v1/wsdl/jobs").file(file))
			.andExpect(status().isAccepted())
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8);
		JsonNode node = objectMapper.readTree(json);
		String jobId = node.get("jobId").asText();

		String status = "QUEUED";
		for (int i = 0; i < 100; i++) {
			String statusJson = mockMvc.perform(get("/api/v1/wsdl/jobs/" + jobId))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString(StandardCharsets.UTF_8);
			status = JsonPath.read(statusJson, "$.status");
			if ("SUCCEEDED".equals(status)) {
				break;
			}
			if ("FAILED".equals(status)) {
				throw new AssertionError(statusJson);
			}
			TimeUnit.MILLISECONDS.sleep(100);
		}
		assertThat(status).isEqualTo("SUCCEEDED");

		mockMvc.perform(get("/api/v1/wsdl/jobs/" + jobId + "/download"))
			.andExpect(status().isOk())
			.andExpect(content().contentType("application/zip"))
			.andExpect(result -> assertThat(result.getResponse().getContentAsByteArray()).isNotEmpty());
	}
}
