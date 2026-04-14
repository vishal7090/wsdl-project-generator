package com.vks.wsdl.project.generator.api;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.vks.wsdl.project.generator.api.dto.CodegenOptionsDto;
import com.vks.wsdl.project.generator.api.dto.JobStatusResponse;
import com.vks.wsdl.project.generator.api.dto.JobSubmissionResponse;
import com.vks.wsdl.project.generator.api.dto.WsdlJsonGenerateRequest;
import com.vks.wsdl.project.generator.job.JobRecord;
import com.vks.wsdl.project.generator.job.JobStatus;
import com.vks.wsdl.project.generator.job.JobStore;
import com.vks.wsdl.project.generator.job.WsdlJobService;
import com.vks.wsdl.project.generator.service.WsdlCodegenService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/wsdl")
@Validated
public class WsdlCodegenController {

	private static final MediaType ZIP_MEDIA_TYPE = MediaType.parseMediaType("application/zip");

	private final WsdlCodegenService codegenService;

	private final WsdlJobService jobService;

	private final JobStore jobStore;

	public WsdlCodegenController(WsdlCodegenService codegenService, WsdlJobService jobService, JobStore jobStore) {
		this.codegenService = codegenService;
		this.jobService = jobService;
		this.jobStore = jobStore;
	}

	@PostMapping(value = "/generate", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = "application/zip")
	public ResponseEntity<byte[]> generateFromMultipart(@RequestPart("file") MultipartFile file,
			@RequestPart(value = "options", required = false) CodegenOptionsDto options) throws IOException {
		if (file.isEmpty()) {
			throw new IllegalArgumentException("Multipart part 'file' must not be empty");
		}
		CodegenOptionsDto effective = options != null ? options : new CodegenOptionsDto();
		PathHolder holder = writeTempWsdl(file);
		try {
			byte[] zip = codegenService.generateZipFromFile(holder.path(), effective);
			return ResponseEntity.ok()
				.contentType(ZIP_MEDIA_TYPE)
				.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"wsdl-generated.zip\"")
				.body(zip);
		}
		finally {
			Files.deleteIfExists(holder.path());
		}
	}

	@PostMapping(value = "/generate", consumes = MediaType.APPLICATION_JSON_VALUE, produces = "application/zip")
	public ResponseEntity<byte[]> generateFromJson(@Valid @RequestBody WsdlJsonGenerateRequest request) {
		CodegenOptionsDto effective = request.getOptions() != null ? request.getOptions() : new CodegenOptionsDto();
		byte[] zip = codegenService.generateZipFromUrl(java.net.URI.create(request.getWsdlUrl()), effective);
		return ResponseEntity.ok()
			.contentType(ZIP_MEDIA_TYPE)
			.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"wsdl-generated.zip\"")
			.body(zip);
	}

	@PostMapping(value = "/jobs", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<JobSubmissionResponse> createJobFromMultipart(@RequestPart("file") MultipartFile file,
			@RequestPart(value = "options", required = false) CodegenOptionsDto options) throws IOException {
		if (file.isEmpty()) {
			throw new IllegalArgumentException("Multipart part 'file' must not be empty");
		}
		CodegenOptionsDto effective = options != null ? options : new CodegenOptionsDto();
		JobRecord job = jobService.enqueueFromUpload(file, effective);
		return ResponseEntity.status(HttpStatus.ACCEPTED).body(new JobSubmissionResponse(job.getId(), JobStatus.QUEUED));
	}

	@PostMapping(value = "/jobs", consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<JobSubmissionResponse> createJobFromJson(@Valid @RequestBody WsdlJsonGenerateRequest request) {
		CodegenOptionsDto effective = request.getOptions() != null ? request.getOptions() : new CodegenOptionsDto();
		JobRecord job = jobService.enqueueFromUrl(request.getWsdlUrl(), effective);
		return ResponseEntity.status(HttpStatus.ACCEPTED).body(new JobSubmissionResponse(job.getId(), JobStatus.QUEUED));
	}

	@GetMapping("/jobs/{jobId}")
	public ResponseEntity<JobStatusResponse> jobStatus(@PathVariable UUID jobId) {
		return jobStore.find(jobId)
			.map(job -> ResponseEntity.ok(toResponse(job)))
			.orElseGet(() -> ResponseEntity.notFound().build());
	}

	@GetMapping("/jobs/{jobId}/download")
	public ResponseEntity<Resource> download(@PathVariable UUID jobId) throws IOException {
		JobRecord job = jobStore.find(jobId).orElse(null);
		if (job == null) {
			return ResponseEntity.notFound().build();
		}
		if (job.getStatus() != JobStatus.SUCCEEDED) {
			return ResponseEntity.status(HttpStatus.CONFLICT).build();
		}
		var zip = job.getArtifactPath();
		if (!Files.isRegularFile(zip)) {
			return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
		}
		Resource resource = new FileSystemResource(zip);
		return ResponseEntity.ok()
			.contentType(ZIP_MEDIA_TYPE)
			.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"wsdl-gen-" + jobId + ".zip\"")
			.contentLength(Files.size(zip))
			.body(resource);
	}

	private static JobStatusResponse toResponse(JobRecord job) {
		return new JobStatusResponse(job.getId(), job.getStatus(), job.getMessage(), job.getCreatedAt(),
				job.getFinishedAt());
	}

	private record PathHolder(Path path) {
	}

	private static PathHolder writeTempWsdl(MultipartFile file) throws IOException {
		Path tmp = Files.createTempFile("wsdl-upload-", ".wsdl");
		file.transferTo(tmp);
		return new PathHolder(tmp);
	}
}
