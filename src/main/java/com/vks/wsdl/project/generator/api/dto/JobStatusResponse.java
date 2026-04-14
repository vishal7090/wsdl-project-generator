package com.vks.wsdl.project.generator.api.dto;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.vks.wsdl.project.generator.job.JobStatus;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record JobStatusResponse(UUID jobId, JobStatus status, String message, Instant createdAt,
		Instant finishedAt) {
}
