package com.vks.wsdl.project.generator.job;

import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;

import com.vks.wsdl.project.generator.api.dto.CodegenOptionsDto;

public class JobRecord {

	private final UUID id;

	private final Path workDir;

	private final Instant createdAt = Instant.now();

	private final CodegenOptionsDto options;

	/**
	 * When non-null, generation uses this remote WSDL URL; otherwise the uploaded file under {@code workDir/wsdl/}.
	 */
	private final String remoteWsdlUrl;

	private volatile JobStatus status = JobStatus.QUEUED;

	private volatile String message;

	private volatile Instant finishedAt;

	public JobRecord(UUID id, Path workDir, CodegenOptionsDto options, String remoteWsdlUrl) {
		this.id = id;
		this.workDir = workDir;
		this.options = options;
		this.remoteWsdlUrl = remoteWsdlUrl;
	}

	public UUID getId() {
		return id;
	}

	public Path getWorkDir() {
		return workDir;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public CodegenOptionsDto getOptions() {
		return options;
	}

	public String getRemoteWsdlUrl() {
		return remoteWsdlUrl;
	}

	public boolean isRemote() {
		return remoteWsdlUrl != null;
	}

	public JobStatus getStatus() {
		return status;
	}

	public void setStatus(JobStatus status) {
		this.status = status;
	}

	public String getMessage() {
		return message;
	}

	public void setMessage(String message) {
		this.message = message;
	}

	public Instant getFinishedAt() {
		return finishedAt;
	}

	public void setFinishedAt(Instant finishedAt) {
		this.finishedAt = finishedAt;
	}

	public Path getArtifactPath() {
		return workDir.resolve("artifact.zip");
	}

	public Path getUploadedWsdlPath() {
		return workDir.resolve("wsdl").resolve("input.wsdl");
	}
}
