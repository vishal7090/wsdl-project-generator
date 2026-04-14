package com.vks.wsdl.project.generator.config;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

@ConfigurationProperties(prefix = "app.codegen")
public class CodegenProperties {

	/**
	 * Root directory for codegen workspaces (jobs, MCP default exports, sync scratch). Defaults to a
	 * {@code generated} directory relative to the process working directory (not {@code target/}).
	 */
	private Path workRoot = Path.of("generated");

	/**
	 * How long completed/failed job artifacts are retained before deletion.
	 */
	private Duration jobTtl = Duration.ofHours(1);

	/**
	 * Interval between TTL cleanup runs (milliseconds), used by the job store scheduler.
	 */
	private long cleanupIntervalMs = 60_000L;

	/**
	 * Bounded pool for async WSDL jobs.
	 */
	private int asyncPoolSize = 4;

	/**
	 * Allowed hosts for remote {@code wsdlUrl} (case-insensitive, no wildcards).
	 * When empty, remote URLs are rejected unless {@link #dangerouslyAllowAllRemoteHosts} is true.
	 */
	private List<String> allowedUrlHosts = new ArrayList<>();

	/**
	 * If true, {@link #allowedUrlHosts} is ignored and any http(s) host is accepted. Use only in trusted environments.
	 */
	private boolean dangerouslyAllowAllRemoteHosts = false;

	private Duration urlConnectTimeout = Duration.ofSeconds(30);

	private Duration urlReadTimeout = Duration.ofSeconds(60);

	/**
	 * Maximum size when fetching a remote WSDL (first response body).
	 */
	private DataSize maxRemoteWsdlSize = DataSize.ofMegabytes(5);

	public Path getWorkRoot() {
		return workRoot;
	}

	public void setWorkRoot(Path workRoot) {
		this.workRoot = workRoot;
	}

	public Duration getJobTtl() {
		return jobTtl;
	}

	public void setJobTtl(Duration jobTtl) {
		this.jobTtl = jobTtl;
	}

	public long getCleanupIntervalMs() {
		return cleanupIntervalMs;
	}

	public void setCleanupIntervalMs(long cleanupIntervalMs) {
		this.cleanupIntervalMs = cleanupIntervalMs;
	}

	public int getAsyncPoolSize() {
		return asyncPoolSize;
	}

	public void setAsyncPoolSize(int asyncPoolSize) {
		this.asyncPoolSize = asyncPoolSize;
	}

	public List<String> getAllowedUrlHosts() {
		return allowedUrlHosts;
	}

	public void setAllowedUrlHosts(List<String> allowedUrlHosts) {
		this.allowedUrlHosts = allowedUrlHosts;
	}

	public boolean isDangerouslyAllowAllRemoteHosts() {
		return dangerouslyAllowAllRemoteHosts;
	}

	public void setDangerouslyAllowAllRemoteHosts(boolean dangerouslyAllowAllRemoteHosts) {
		this.dangerouslyAllowAllRemoteHosts = dangerouslyAllowAllRemoteHosts;
	}

	public Duration getUrlConnectTimeout() {
		return urlConnectTimeout;
	}

	public void setUrlConnectTimeout(Duration urlConnectTimeout) {
		this.urlConnectTimeout = urlConnectTimeout;
	}

	public Duration getUrlReadTimeout() {
		return urlReadTimeout;
	}

	public void setUrlReadTimeout(Duration urlReadTimeout) {
		this.urlReadTimeout = urlReadTimeout;
	}

	public DataSize getMaxRemoteWsdlSize() {
		return maxRemoteWsdlSize;
	}

	public void setMaxRemoteWsdlSize(DataSize maxRemoteWsdlSize) {
		this.maxRemoteWsdlSize = maxRemoteWsdlSize;
	}
}
