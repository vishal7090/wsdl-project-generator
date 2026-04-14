package com.vks.wsdl.project.generator.cli;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.vks.wsdl.project.generator.service.WsdlCodegenService;

import picocli.CommandLine;

/**
 * Runs when the application is started in CLI mode (first program argument {@code codegen}).
 * Shuts down the Spring context with the Picocli exit code.
 */
@Component
@Profile("cli")
public class CliCodegenRunner implements CommandLineRunner {

	private final WsdlCodegenService wsdlCodegenService;

	private final ConfigurableApplicationContext applicationContext;

	public CliCodegenRunner(WsdlCodegenService wsdlCodegenService,
			ConfigurableApplicationContext applicationContext) {
		this.wsdlCodegenService = wsdlCodegenService;
		this.applicationContext = applicationContext;
	}

	@Override
	public void run(String... args) {
		List<String> argv = new ArrayList<>(Arrays.asList(args));
		if (!argv.isEmpty() && "codegen".equals(argv.get(0))) {
			argv.remove(0);
		}
		CodegenCli cli = new CodegenCli(wsdlCodegenService);
		CommandLine commandLine = cli.buildCommandLine();
		int code = commandLine.execute(argv.toArray(String[]::new));
		int exit = SpringApplication.exit(applicationContext, () -> code);
		System.exit(exit);
	}
}
