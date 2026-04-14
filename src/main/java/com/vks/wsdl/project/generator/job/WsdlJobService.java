package com.vks.wsdl.project.generator.job;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.Executor;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.vks.wsdl.project.generator.api.dto.CodegenOptionsDto;
import com.vks.wsdl.project.generator.config.CodegenProperties;
import com.vks.wsdl.project.generator.service.WsdlCodegenService;

@Service
public class WsdlJobService {

	private final JobStore jobStore;

	private final WsdlCodegenService codegenService;

	private final CodegenProperties properties;

	private final Executor wsdlJobExecutor;

	public WsdlJobService(JobStore jobStore, WsdlCodegenService codegenService, CodegenProperties properties,
			@Qualifier("wsdlJobExecutor") Executor wsdlJobExecutor) {
		this.jobStore = jobStore;
		this.codegenService = codegenService;
		this.properties = properties;
		this.wsdlJobExecutor = wsdlJobExecutor;
	}

	public JobRecord enqueueFromUpload(MultipartFile file, CodegenOptionsDto options) {
		UUID id = UUID.randomUUID();
		Path workDir = prepareJobDirectory(id);
		Path wsdlPath = workDir.resolve("wsdl").resolve("input.wsdl");
		try (InputStream in = file.getInputStream()) {
			Files.createDirectories(wsdlPath.getParent());
			Files.copy(in, wsdlPath);
		}
		catch (IOException e) {
			codegenService.deleteQuietly(workDir);
			throw new IllegalStateException("Failed to store uploaded WSDL", e);
		}

		JobRecord job = new JobRecord(id, workDir, copyOptions(options), null);
		jobStore.put(job);
		wsdlJobExecutor.execute(() -> runUploadJob(job));
		return job;
	}

	public JobRecord enqueueFromUrl(String wsdlUrl, CodegenOptionsDto options) {
		URI uri = URI.create(wsdlUrl);
		codegenService.assertRemoteUrlAllowed(uri);

		UUID id = UUID.randomUUID();
		Path workDir = prepareJobDirectory(id);
		JobRecord job = new JobRecord(id, workDir, copyOptions(options), uri.toString());
		jobStore.put(job);
		wsdlJobExecutor.execute(() -> runRemoteJob(job));
		return job;
	}

	private Path prepareJobDirectory(UUID id) {
		try {
			Path root = properties.getWorkRoot().resolve("jobs");
			Files.createDirectories(root);
			return Files.createDirectories(root.resolve(id.toString()));
		}
		catch (IOException e) {
			throw new IllegalStateException("Failed to create job workspace", e);
		}
	}

	private void runUploadJob(JobRecord job) {
		jobStore.updateStatus(job.getId(), JobStatus.RUNNING, null);
		try {
			codegenService.generateArtifact(job.getWorkDir(), job.getUploadedWsdlPath().toAbsolutePath().normalize().toString(),
					job.getOptions());
			jobStore.updateStatus(job.getId(), JobStatus.SUCCEEDED, null);
		}
		catch (Exception ex) {
			jobStore.updateStatus(job.getId(), JobStatus.FAILED, ex.getMessage());
			codegenService.deleteQuietly(job.getWorkDir());
		}
	}

	private void runRemoteJob(JobRecord job) {
		jobStore.updateStatus(job.getId(), JobStatus.RUNNING, null);
		try {
			codegenService.generateArtifact(job.getWorkDir(), job.getRemoteWsdlUrl(), job.getOptions());
			jobStore.updateStatus(job.getId(), JobStatus.SUCCEEDED, null);
		}
		catch (Exception ex) {
			jobStore.updateStatus(job.getId(), JobStatus.FAILED, ex.getMessage());
			codegenService.deleteQuietly(job.getWorkDir());
		}
	}

	private static CodegenOptionsDto copyOptions(CodegenOptionsDto source) {
		CodegenOptionsDto copy = new CodegenOptionsDto();
		if (source == null) {
			return copy;
		}
		copy.setPackageName(source.getPackageName());
		copy.setGenerateClient(source.isGenerateClient());
		copy.setGenerateServer(source.isGenerateServer());
		copy.setAutoNameResolution(source.isAutoNameResolution());
		copy.setExcludes(source.getExcludes() == null ? null : new java.util.ArrayList<>(source.getExcludes()));
		return copy;
	}
}
