package com.vks.wsdl.project.generator.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.apache.cxf.tools.common.ToolContext;
import org.apache.cxf.tools.wsdlto.WSDLToJava;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;

import com.vks.wsdl.project.generator.api.dto.CodegenOptionsDto;
import com.vks.wsdl.project.generator.config.CodegenProperties;

@Service
public class WsdlCodegenService {

	private static final Logger log = LoggerFactory.getLogger(WsdlCodegenService.class);

	private final CodegenProperties properties;

	public WsdlCodegenService(CodegenProperties properties) {
		this.properties = properties;
	}

	public void assertRemoteUrlAllowed(URI uri) {
		String scheme = uri.getScheme();
		if (scheme == null || !scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https")) {
			throw new IllegalArgumentException("Only http(s) WSDL URLs are supported");
		}
		String host = uri.getHost();
		if (host == null || host.isBlank()) {
			throw new IllegalArgumentException("WSDL URL must include a host");
		}
		if (properties.isDangerouslyAllowAllRemoteHosts()) {
			return;
		}
		List<String> allowed = properties.getAllowedUrlHosts();
		if (allowed == null || allowed.isEmpty()) {
			throw new IllegalArgumentException(
					"Remote WSDL URLs are disabled: configure app.codegen.allowed-url-hosts or set app.codegen.dangerously-allow-all-remote-hosts=true (not recommended)");
		}
		String hostLower = host.toLowerCase(Locale.ROOT);
		boolean ok = allowed.stream().map(h -> h.toLowerCase(Locale.ROOT)).anyMatch(h -> h.equals(hostLower));
		if (!ok) {
			throw new IllegalArgumentException("WSDL URL host is not in app.codegen.allowed-url-hosts: " + host);
		}
	}

	public byte[] generateZipFromFile(Path wsdlFile, CodegenOptionsDto options) {
		Path workDir = createScratchDir("sync");
		try {
			generateArtifact(workDir, wsdlFile.toAbsolutePath().normalize().toString(), options);
			return Files.readAllBytes(workDir.resolve("artifact.zip"));
		}
		catch (IOException e) {
			throw new CodegenException("Failed to read generated ZIP", e);
		}
		finally {
			deleteQuietly(workDir);
		}
	}

	public byte[] generateZipFromUrl(URI wsdlUri, CodegenOptionsDto options) {
		assertRemoteUrlAllowed(wsdlUri);
		Path workDir = createScratchDir("sync");
		try {
			generateArtifact(workDir, wsdlUri.toString(), options);
			return Files.readAllBytes(workDir.resolve("artifact.zip"));
		}
		catch (IOException e) {
			throw new CodegenException("Failed to read generated ZIP", e);
		}
		finally {
			deleteQuietly(workDir);
		}
	}

	/**
	 * Writes {@code artifact.zip} under {@code workDir} using CXF {@link WSDLToJava}.
	 */
	public void generateArtifact(Path workDir, String wsdlLocation, CodegenOptionsDto options) {
		Path outDir = workDir.resolve("out");
		try {
			Files.createDirectories(outDir);
		}
		catch (IOException e) {
			throw new CodegenException("Failed to create output directory: " + outDir, e);
		}

		String effectiveWsdl = materializeRemoteWsdlIfNeeded(workDir, wsdlLocation);
		List<String> args = buildArgs(outDir, effectiveWsdl, options);
		WSDLToJava tool = new WSDLToJava(args.toArray(String[]::new));
		ToolContext ctx = new ToolContext();
		ByteArrayOutputStream toolLog = new ByteArrayOutputStream();
		try {
			tool.run(ctx, toolLog);
		}
		catch (Exception e) {
			String logText = toolLog.toString(StandardCharsets.UTF_8);
			throw new CodegenException("CXF wsdl2java failed: " + e.getMessage(), logText, e);
		}

		try {
			if (!containsJavaFile(outDir)) {
				throw new CodegenException("CXF wsdl2java produced no Java files under " + outDir,
						toolLog.toString(StandardCharsets.UTF_8), null);
			}
		}
		catch (IOException e) {
			throw new CodegenException("Failed to inspect generated sources", toolLog.toString(StandardCharsets.UTF_8),
					e);
		}

		Path zipPath = workDir.resolve("artifact.zip");
		try {
			zipJavaSources(outDir, zipPath);
		}
		catch (IOException e) {
			throw new CodegenException("Failed to create ZIP archive", toolLog.toString(StandardCharsets.UTF_8), e);
		}
	}

	private List<String> buildArgs(Path outDir, String wsdlLocation, CodegenOptionsDto options) {
		List<String> args = new ArrayList<>();
		args.add("-d");
		args.add(outDir.toAbsolutePath().normalize().toString());
		if (options.getPackageName() != null && !options.getPackageName().isBlank()) {
			args.add("-p");
			args.add(options.getPackageName().trim());
		}
		if (options.isGenerateClient()) {
			args.add("-client");
		}
		if (options.isGenerateServer()) {
			args.add("-server");
		}
		if (options.isAutoNameResolution()) {
			args.add("-autoNameResolution");
		}
		for (String ex : options.getExcludes()) {
			if (ex != null && !ex.isBlank()) {
				args.add("-exclude");
				args.add(ex.trim());
			}
		}
		args.add(wsdlLocation);
		return args;
	}

	private String materializeRemoteWsdlIfNeeded(Path workDir, String wsdlLocation) {
		if (!isRemoteLocation(wsdlLocation)) {
			return wsdlLocation;
		}
		URI uri = URI.create(wsdlLocation);
		assertRemoteUrlAllowed(uri);
		Path target = workDir.resolve("wsdl").resolve("remote.wsdl");
		try {
			Files.createDirectories(target.getParent());
		}
		catch (IOException e) {
			throw new CodegenException("Failed to create directory for remote WSDL: " + target.getParent(), e);
		}
		fetchRemoteWsdl(uri, target);
		return target.toAbsolutePath().normalize().toString();
	}

	private static boolean isRemoteLocation(String wsdlLocation) {
		String lower = wsdlLocation.toLowerCase(Locale.ROOT);
		return lower.startsWith("http://") || lower.startsWith("https://");
	}

	private void fetchRemoteWsdl(URI uri, Path target) {
		HttpClient client = HttpClient.newBuilder()
			.connectTimeout(properties.getUrlConnectTimeout())
			.followRedirects(HttpClient.Redirect.NORMAL)
			.build();
		HttpRequest request = HttpRequest.newBuilder(uri)
			.timeout(properties.getUrlReadTimeout())
			.GET()
			.build();
		try {
			HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
			if (response.statusCode() / 100 != 2) {
				throw new CodegenException("Unexpected HTTP status fetching WSDL: " + response.statusCode());
			}
			long maxBytes = properties.getMaxRemoteWsdlSize().toBytes();
			try (InputStream in = response.body(); OutputStream out = Files.newOutputStream(target)) {
				byte[] buffer = new byte[8192];
				long total = 0;
				int read;
				while ((read = in.read(buffer)) != -1) {
					total += read;
					if (total > maxBytes) {
						throw new CodegenException("Remote WSDL exceeded configured maximum size: " + properties.getMaxRemoteWsdlSize());
					}
					out.write(buffer, 0, read);
				}
			}
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new CodegenException("Interrupted while downloading WSDL", e);
		}
		catch (IOException e) {
			throw new CodegenException("Failed to download WSDL: " + e.getMessage(), e);
		}
	}

	private boolean containsJavaFile(Path root) throws IOException {
		var found = new boolean[] { false };
		Files.walkFileTree(root, new SimpleFileVisitor<>() {
			@Override
			public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
				if (file.getFileName().toString().endsWith(".java")) {
					found[0] = true;
					return FileVisitResult.TERMINATE;
				}
				return FileVisitResult.CONTINUE;
			}
		});
		return found[0];
	}

	private void zipJavaSources(Path sourceRoot, Path zipFile) throws IOException {
		try (OutputStream fos = Files.newOutputStream(zipFile); ZipOutputStream zos = new ZipOutputStream(fos)) {
			Files.walkFileTree(sourceRoot, new SimpleFileVisitor<>() {
				@Override
				public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
					if (!file.getFileName().toString().endsWith(".java")) {
						return FileVisitResult.CONTINUE;
					}
					Path relative = sourceRoot.relativize(file);
					String entryName = relative.toString().replace('\\', '/');
					zos.putNextEntry(new ZipEntry(entryName));
					Files.copy(file, zos);
					zos.closeEntry();
					return FileVisitResult.CONTINUE;
				}
			});
		}
	}

	private Path createScratchDir(String prefix) {
		try {
			Path root = properties.getWorkRoot();
			Files.createDirectories(root);
			return Files.createTempDirectory(root, prefix + "-" + UUID.randomUUID() + "-");
		}
		catch (IOException e) {
			throw new CodegenException("Failed to create workspace under " + properties.getWorkRoot(), e);
		}
	}

	public void deleteQuietly(Path dir) {
		if (dir == null || !Files.exists(dir)) {
			return;
		}
		try {
			FileSystemUtils.deleteRecursively(dir);
		}
		catch (Exception ex) {
			log.warn("Could not delete {}: {}", dir, ex.getMessage());
		}
	}
}
