package com.vks.wsdl.project.generator.cli;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import com.vks.wsdl.project.generator.api.dto.CodegenOptionsDto;
import com.vks.wsdl.project.generator.service.CodegenException;
import com.vks.wsdl.project.generator.service.WsdlCodegenService;

import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.Spec;

/**
 * Picocli command tree for {@code codegen sync} (and future subcommands). Built from a non-Spring
 * holder so inner commands capture codegen services from the outer instance.
 */
public final class CodegenCli {

	private final WsdlCodegenService wsdlCodegenService;

	public CodegenCli(WsdlCodegenService wsdlCodegenService) {
		this.wsdlCodegenService = wsdlCodegenService;
	}

	public CommandLine buildCommandLine() {
		CommandLine cmd = new CommandLine(new Root());
		cmd.addSubcommand("sync", new SyncCommand());
		cmd.setExecutionExceptionHandler(this::handleExecutionException);
		return cmd;
	}

	private int handleExecutionException(Exception ex, CommandLine commandLine, CommandLine.ParseResult parseResult) {
		if (ex instanceof CodegenException ce) {
			System.err.println(ce.getMessage());
			if (ce.getToolLog() != null && !ce.getToolLog().isBlank()) {
				System.err.println(ce.getToolLog());
			}
			return 1;
		}
		if (ex instanceof IllegalArgumentException iae) {
			System.err.println(iae.getMessage());
			return 2;
		}
		ex.printStackTrace(System.err);
		return 1;
	}

	@Command(name = "codegen", mixinStandardHelpOptions = true, headerHeading = "WSDL codegen CLI%n", description = {
			"Generate a ZIP of Java sources from a WSDL using Apache CXF wsdl2java.",
			"Use the 'sync' subcommand to generate locally." })
	public final class Root implements Runnable {

		@Spec
		private CommandSpec spec;

		@Override
		public void run() {
			throw new ParameterException(spec.commandLine(), "Missing subcommand. Try: codegen sync --help");
		}
	}

	@Command(name = "sync", mixinStandardHelpOptions = true, headerHeading = "Generate ZIP (blocking)%n", description = "Run CXF wsdl2java and write a ZIP of .java files to --out.")
	public final class SyncCommand implements Callable<Integer> {

		@Spec
		private CommandSpec spec;

		@Option(names = { "-f", "--file" }, description = "Path to a local WSDL file")
		private Path file;

		@Option(names = { "-u", "--url" }, description = "Remote WSDL URL (http/https); host must be allowed in configuration")
		private URI url;

		@Option(names = { "-o", "--out" }, required = true, description = "Output path for the generated .zip")
		private Path out;

		@Option(names = { "-p", "--package" }, description = "Target Java package (-p)")
		private String packageName;

		@Option(names = { "--client" }, negatable = true, description = "Generate client stubs (default: true)")
		private boolean client = true;

		@Option(names = { "--server" }, description = "Generate server stubs (-server)")
		private boolean server;

		@Option(names = { "--auto-name-resolution" }, negatable = true, description = "Pass -autoNameResolution (default: true)")
		private boolean autoNameResolution = true;

		@Option(names = "--exclude", description = "Repeatable; passed as -exclude to wsdl2java")
		private List<String> excludes = new ArrayList<>();

		@Override
		public Integer call() throws Exception {
			if ((file == null) == (url == null)) {
				throw new ParameterException(spec.commandLine(), "Specify exactly one of --file or --url");
			}
			CodegenOptionsDto options = new CodegenOptionsDto();
			options.setPackageName(packageName);
			options.setGenerateClient(client);
			options.setGenerateServer(server);
			options.setAutoNameResolution(autoNameResolution);
			options.setExcludes(excludes == null ? List.of() : excludes);

			byte[] zip;
			if (file != null) {
				if (!Files.isRegularFile(file)) {
					throw new IllegalArgumentException("Not a regular file: " + file);
				}
				zip = wsdlCodegenService.generateZipFromFile(file.toAbsolutePath().normalize(), options);
			}
			else {
				wsdlCodegenService.assertRemoteUrlAllowed(url);
				zip = wsdlCodegenService.generateZipFromUrl(url, options);
			}

			Path parent = out.toAbsolutePath().getParent();
			if (parent != null) {
				Files.createDirectories(parent);
			}
			Files.write(out, zip);
			System.out.println("Wrote " + out.toAbsolutePath().normalize() + " (" + zip.length + " bytes)");
			return 0;
		}
	}
}
