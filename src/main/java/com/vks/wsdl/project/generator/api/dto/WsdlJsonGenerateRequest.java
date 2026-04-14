package com.vks.wsdl.project.generator.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public class WsdlJsonGenerateRequest {

	@NotBlank
	@Pattern(regexp = "https?://.+", message = "wsdlUrl must be an http(s) URL")
	private String wsdlUrl;

	@Valid
	private CodegenOptionsDto options = new CodegenOptionsDto();

	public String getWsdlUrl() {
		return wsdlUrl;
	}

	public void setWsdlUrl(String wsdlUrl) {
		this.wsdlUrl = wsdlUrl;
	}

	public CodegenOptionsDto getOptions() {
		return options;
	}

	public void setOptions(CodegenOptionsDto options) {
		this.options = options != null ? options : new CodegenOptionsDto();
	}
}
