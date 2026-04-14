package com.vks.wsdl.project.generator.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;

import com.vks.wsdl.project.generator.service.WsdlCodegenService;

class CodegenCliTest {

	@Test
	void syncHelpReturnsZero() {
		WsdlCodegenService service = mock(WsdlCodegenService.class);
		CodegenCli cli = new CodegenCli(service);
		int exit = cli.buildCommandLine().execute("sync", "--help");
		assertThat(exit).isZero();
	}

	@Test
	void missingSubcommandReturnsNonZero() {
		WsdlCodegenService service = mock(WsdlCodegenService.class);
		CodegenCli cli = new CodegenCli(service);
		int exit = cli.buildCommandLine().execute();
		assertThat(exit).isNotZero();
	}
}
