package com.vks.wsdl.project.generator.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;

import com.vks.wsdl.project.generator.api.dto.CodegenOptionsDto;

@SpringBootTest
class WsdlCodegenServiceTest {

	@Autowired
	private WsdlCodegenService wsdlCodegenService;

	@Test
	void generatesNonEmptyZipFromWsdlFile(@TempDir Path tempDir) throws Exception {
		Path wsdl = tempDir.resolve("svc.wsdl");
		try (var in = new ClassPathResource("sample.wsdl").getInputStream()) {
			Files.copy(in, wsdl);
		}
		CodegenOptionsDto options = new CodegenOptionsDto();
		options.setPackageName("com.example.gen");
		byte[] zip = wsdlCodegenService.generateZipFromFile(wsdl, options);
		assertThat(zip).isNotEmpty();
		try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zip))) {
			assertThat(zis.getNextEntry()).isNotNull();
		}
	}
}
