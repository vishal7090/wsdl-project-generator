package com.vks.wsdl.project.generator.service;

public class CodegenException extends RuntimeException {

	private final String toolLog;

	public CodegenException(String message) {
		this(message, null, null);
	}

	public CodegenException(String message, Throwable cause) {
		this(message, null, cause);
	}

	public CodegenException(String message, String toolLog, Throwable cause) {
		super(message, cause);
		this.toolLog = toolLog;
	}

	public String getToolLog() {
		return toolLog;
	}
}
