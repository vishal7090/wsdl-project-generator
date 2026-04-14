package com.vks.wsdl.project.generator;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class WsdlProjectGeneratorApplication {

	public static void main(String[] args) {
		boolean cli = args.length > 0 && "codegen".equals(args[0]);
		SpringApplication app = new SpringApplication(WsdlProjectGeneratorApplication.class);
		if (cli) {
			app.setWebApplicationType(WebApplicationType.NONE);
			app.setAdditionalProfiles("cli");
		}
		app.run(args);
	}

}
