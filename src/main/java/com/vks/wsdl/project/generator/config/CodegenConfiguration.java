package com.vks.wsdl.project.generator.config;

import java.util.concurrent.Executor;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableConfigurationProperties(CodegenProperties.class)
@EnableScheduling
public class CodegenConfiguration {

	@Bean("wsdlJobExecutor")
	Executor wsdlJobExecutor(CodegenProperties properties) {
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		executor.setThreadNamePrefix("wsdl-job-");
		executor.setCorePoolSize(properties.getAsyncPoolSize());
		executor.setMaxPoolSize(properties.getAsyncPoolSize());
		executor.setQueueCapacity(256);
		executor.initialize();
		return executor;
	}
}
