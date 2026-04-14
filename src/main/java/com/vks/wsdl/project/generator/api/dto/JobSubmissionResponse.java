package com.vks.wsdl.project.generator.api.dto;

import java.util.UUID;

import com.vks.wsdl.project.generator.job.JobStatus;

public record JobSubmissionResponse(UUID jobId, JobStatus status) {
}
