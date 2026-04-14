package com.vks.wsdl.project.generator.job;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

import com.vks.wsdl.project.generator.config.CodegenProperties;

@Component
public class JobStore {

	private static final Logger log = LoggerFactory.getLogger(JobStore.class);

	private final CodegenProperties properties;

	private final Map<UUID, JobRecord> jobs = new ConcurrentHashMap<>();

	public JobStore(CodegenProperties properties) {
		this.properties = properties;
	}

	public void put(JobRecord record) {
		jobs.put(record.getId(), record);
	}

	public Optional<JobRecord> find(UUID id) {
		return Optional.ofNullable(jobs.get(id));
	}

	public void updateStatus(UUID id, JobStatus status, String message) {
		JobRecord record = jobs.get(id);
		if (record == null) {
			return;
		}
		record.setStatus(status);
		record.setMessage(message);
		if (status == JobStatus.SUCCEEDED || status == JobStatus.FAILED) {
			record.setFinishedAt(Instant.now());
		}
	}

	@Scheduled(fixedDelayString = "${app.codegen.cleanup-interval-ms:60000}")
	public void purgeExpiredJobs() {
		Instant cutoff = Instant.now().minus(properties.getJobTtl());
		for (Map.Entry<UUID, JobRecord> e : jobs.entrySet()) {
			JobRecord job = e.getValue();
			if (job.getFinishedAt() != null && job.getFinishedAt().isBefore(cutoff)) {
				deleteJobArtifacts(job);
				jobs.remove(e.getKey(), job);
			}
		}
	}

	private void deleteJobArtifacts(JobRecord job) {
		try {
			if (Files.isDirectory(job.getWorkDir())) {
				FileSystemUtils.deleteRecursively(job.getWorkDir());
			}
		}
		catch (IOException ex) {
			log.warn("Failed to delete job directory {}: {}", job.getWorkDir(), ex.getMessage());
		}
	}
}
