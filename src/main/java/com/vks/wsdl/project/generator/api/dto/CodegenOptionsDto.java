package com.vks.wsdl.project.generator.api.dto;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class CodegenOptionsDto {

	private String packageName;

	private boolean generateClient = true;

	private boolean generateServer = false;

	private boolean autoNameResolution = true;

	private List<String> excludes = new ArrayList<>();

	public String getPackageName() {
		return packageName;
	}

	public void setPackageName(String packageName) {
		this.packageName = packageName;
	}

	public boolean isGenerateClient() {
		return generateClient;
	}

	public void setGenerateClient(boolean generateClient) {
		this.generateClient = generateClient;
	}

	public boolean isGenerateServer() {
		return generateServer;
	}

	public void setGenerateServer(boolean generateServer) {
		this.generateServer = generateServer;
	}

	public boolean isAutoNameResolution() {
		return autoNameResolution;
	}

	public void setAutoNameResolution(boolean autoNameResolution) {
		this.autoNameResolution = autoNameResolution;
	}

	public List<String> getExcludes() {
		return excludes;
	}

	public void setExcludes(List<String> excludes) {
		this.excludes = excludes != null ? excludes : new ArrayList<>();
	}
}
