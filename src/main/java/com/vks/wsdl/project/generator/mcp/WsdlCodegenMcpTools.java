package com.vks.wsdl.project.generator.mcp;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.vks.wsdl.project.generator.api.dto.CodegenOptionsDto;
import com.vks.wsdl.project.generator.config.CodegenProperties;
import com.vks.wsdl.project.generator.service.WsdlCodegenService;

import org.springaicommunity.mcp.annotation.McpTool;
import org.springaicommunity.mcp.annotation.McpToolParam;

/**
 * MCP tools exposing CXF wsdl2java ZIP generation to MCP clients (Cursor, Claude Desktop, etc.).
 * Disabled in {@code cli} profile where the app runs without a servlet container.
 */
@Component
@Profile("!cli")
public class WsdlCodegenMcpTools {

	private final WsdlCodegenService wsdlCodegenService;

	private final CodegenProperties codegenProperties;

	public WsdlCodegenMcpTools(WsdlCodegenService wsdlCodegenService, CodegenProperties codegenProperties) {
		this.wsdlCodegenService = wsdlCodegenService;
		this.codegenProperties = codegenProperties;
	}

	public record WsdlCodegenToolResult(String outputZipPath, long sizeBytes, String status) {
	}

	@McpTool(name = "generateWsdlJavaZipFromFile", description = "Generate a ZIP of Java sources from a local WSDL file using Apache CXF wsdl2java (same as REST /api/v1/wsdl/generate).")
	public WsdlCodegenToolResult generateWsdlJavaZipFromFile(
			@McpToolParam(description = "Absolute or relative path to the .wsdl file on the server filesystem", required = true) String wsdlPath,
			@McpToolParam(description = "Output path for the .zip; if omitted, writes under <work-root>/mcp-exports/ (default work-root is ./generated/)", required = false) String outputZipPath,
			@McpToolParam(description = "Optional Java package name (-p)", required = false) String packageName,
			@McpToolParam(description = "Generate client stubs (default true)", required = false) Boolean generateClient,
			@McpToolParam(description = "Generate server stubs (default false)", required = false) Boolean generateServer,
			@McpToolParam(description = "Use -autoNameResolution (default true)", required = false) Boolean autoNameResolution,
			@McpToolParam(description = "Optional list of -exclude values for wsdl2java", required = false) List<String> excludes)
			throws Exception {
		Path wsdl = Path.of(wsdlPath).toAbsolutePath().normalize();
		if (!Files.isRegularFile(wsdl)) {
			throw new IllegalArgumentException("WSDL path is not a regular file: " + wsdl);
		}
		CodegenOptionsDto options = buildOptions(packageName, generateClient, generateServer, autoNameResolution, excludes);
		byte[] zip = wsdlCodegenService.generateZipFromFile(wsdl, options);
		Path out = resolveOutputZipPath(outputZipPath);
		Files.createDirectories(out.getParent());
		Files.write(out, zip);
		return new WsdlCodegenToolResult(out.toString(), zip.length, "OK");
	}

	@McpTool(name = "generateWsdlJavaZipFromUrl", description = "Generate a ZIP of Java sources from a remote http(s) WSDL URL. Host must be allowed via app.codegen.allowed-url-hosts unless dangerously-allow-all-remote-hosts is enabled.")
	public WsdlCodegenToolResult generateWsdlJavaZipFromUrl(
			@McpToolParam(description = "http(s) URL of the WSDL", required = true) String wsdlUrl,
			@McpToolParam(description = "Output path for the .zip; if omitted, writes under <work-root>/mcp-exports/ (default ./generated/)", required = false) String outputZipPath,
			@McpToolParam(description = "Optional Java package name (-p)", required = false) String packageName,
			@McpToolParam(description = "Generate client stubs (default true)", required = false) Boolean generateClient,
			@McpToolParam(description = "Generate server stubs (default false)", required = false) Boolean generateServer,
			@McpToolParam(description = "Use -autoNameResolution (default true)", required = false) Boolean autoNameResolution,
			@McpToolParam(description = "Optional list of -exclude values for wsdl2java", required = false) List<String> excludes)
			throws Exception {
		URI uri = URI.create(wsdlUrl);
		wsdlCodegenService.assertRemoteUrlAllowed(uri);
		CodegenOptionsDto options = buildOptions(packageName, generateClient, generateServer, autoNameResolution, excludes);
		byte[] zip = wsdlCodegenService.generateZipFromUrl(uri, options);
		Path out = resolveOutputZipPath(outputZipPath);
		Files.createDirectories(out.getParent());
		Files.write(out, zip);
		return new WsdlCodegenToolResult(out.toString(), zip.length, "OK");
	}

	private CodegenOptionsDto buildOptions(String packageName, Boolean generateClient, Boolean generateServer,
			Boolean autoNameResolution, List<String> excludes) {
		CodegenOptionsDto options = new CodegenOptionsDto();
		if (packageName != null && !packageName.isBlank()) {
			options.setPackageName(packageName.trim());
		}
		if (generateClient != null) {
			options.setGenerateClient(generateClient);
		}
		if (generateServer != null) {
			options.setGenerateServer(generateServer);
		}
		if (autoNameResolution != null) {
			options.setAutoNameResolution(autoNameResolution);
		}
		if (excludes != null && !excludes.isEmpty()) {
			options.setExcludes(new ArrayList<>(excludes));
		}
		return options;
	}

	private Path resolveOutputZipPath(String outputZipPath) throws java.io.IOException {
		if (outputZipPath != null && !outputZipPath.isBlank()) {
			return Path.of(outputZipPath).toAbsolutePath().normalize();
		}
		Path dir = codegenProperties.getWorkRoot().resolve("mcp-exports");
		Files.createDirectories(dir);
		return dir.resolve("wsdl-gen-" + UUID.randomUUID() + ".zip").toAbsolutePath().normalize();
	}
}
