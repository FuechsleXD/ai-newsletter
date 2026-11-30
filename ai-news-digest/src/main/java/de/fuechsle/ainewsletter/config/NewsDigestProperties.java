package de.fuechsle.ainewsletter.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Period;
import java.util.List;
import java.util.Locale;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * All application defaults in one place (see docs/12-defaults.md). Every value can be overridden in
 * application.yml or via environment variables; where a database column exists, it overrides the
 * default at runtime.
 *
 * <p>Providers, models, prices, recipients and schedules are intentionally not part of this class:
 * they live in the database only (ADR-013).
 */
@Validated
@ConfigurationProperties(prefix = "newsdigest")
public record NewsDigestProperties(
    @Valid @NotNull @DefaultValue Run run,
    @Valid @NotNull @DefaultValue Ai ai,
    @Valid @NotNull @DefaultValue Prompts prompts,
    @Valid @NotNull @DefaultValue Providers providers,
    @Valid @NotNull @DefaultValue Auth auth,
    @Valid @NotNull @DefaultValue Secrets secrets,
    @Valid @NotNull @DefaultValue UrlCheck urlCheck,
    @Valid @NotNull @DefaultValue Budget budget,
    @Valid @NotNull @DefaultValue Process process,
    @Valid @NotNull @DefaultValue Render render,
    @Valid @NotNull @DefaultValue Output output,
    @Valid @NotNull @DefaultValue Mail mail,
    @Valid @NotNull @DefaultValue Storage storage,
    @Valid @NotNull @DefaultValue Retention retention,
    @Valid @NotNull @DefaultValue Scheduler scheduler,
    @Valid @NotNull @DefaultValue Maintenance maintenance,
    @Valid @NotNull @DefaultValue Metrics metrics,
    @Valid @NotNull @DefaultValue Api api,
    @Valid @NotNull @DefaultValue Eval eval,
    @Valid @NotNull @DefaultValue Aws aws) {

  /**
   * Run defaults.
   *
   * @param configReloadInterval how often the scheduler reloads topics and schedules from the
   *     database
   * @param maxDuration a run that is still RUNNING after this time is cancelled by the maintenance
   *     job and the operator is informed
   */
  public record Run(
      @Min(1) @DefaultValue("7") int initialLookbackDays,
      @NotNull @DefaultValue("60s") Duration configReloadInterval,
      @Min(1) @DefaultValue("3") int maxManualRunsPerTopicPerHour,
      @NotNull @DefaultValue("3h") Duration maxDuration) {}

  /**
   * Scheduled starts from the {@code schedule} table (ADR-019).
   *
   * @param enabled starts runs on schedule; on in profile {@code prod} only, so local work and
   *     tests never start real runs by themselves
   * @param misfireGrace on start of the app, a scheduled start missed within this time (instance or
   *     app was down) is made up once
   */
  public record Scheduler(
      @DefaultValue("false") boolean enabled, @NotNull @DefaultValue("6h") Duration misfireGrace) {}

  /**
   * Maintenance job: cancels overdue runs, applies the retention periods and starts the history
   * cleanup of the engine. It runs shortly after the start of the app and then at a fixed interval,
   * not at a fixed time of day, because the instance may only run for a short time (ADR-019).
   */
  public record Maintenance(
      @DefaultValue("true") boolean enabled,
      @NotNull @DefaultValue("10m") Duration initialDelay,
      @NotNull @DefaultValue("24h") Duration interval) {}

  /**
   * Metrics export (docs/11-deployment-cicd.md, "Monitoring").
   *
   * @param cloudwatchEnabled sends the app metrics to CloudWatch; on in profile {@code prod} only
   * @param namespace CloudWatch namespace; the instance role may only write to this one
   * @param step how often the metrics are sent; the last values are sent on shutdown
   */
  public record Metrics(
      @DefaultValue("false") boolean cloudwatchEnabled,
      @NotBlank @DefaultValue("NewsDigest") String namespace,
      @NotNull @DefaultValue("1m") Duration step) {}

  /** Model and research defaults. */
  public record Ai(
      @NotNull @DefaultValue("300s") Duration callTimeout,
      /**
       * Used when {@code ai_model.max_output_tokens} is NULL; the Anthropic API requires a value.
       */
      @Min(1) @DefaultValue("16000") int defaultMaxOutputTokens,
      /** Upper limit of web searches per research call (cost guard). */
      @Min(1) @DefaultValue("15") int maxWebSearchesPerCall,
      /** Concurrent calls per provider (research, repair, aggregation); protects rate limits. */
      @Min(1) @DefaultValue("2") int maxConcurrentCallsPerProvider,
      /**
       * Longest wait for a free call slot; then the engine retries the job. Together with the call
       * timeouts of one job it must stay below {@code process.job-lock-time} (checked on start).
       */
      @NotNull @DefaultValue("5m") Duration maxWaitForCallSlot,
      @Min(1) @DefaultValue("10") int maxItemsPerModel,
      @Min(0) @DefaultValue("1") int jsonRepairAttempts,
      @Min(1) @DefaultValue("90") int duplicateLookbackDays,
      @DefaultValue("true") boolean passPreviousHeadlinesToAggregator) {}

  /** Active prompt version per prompt (src/main/resources/prompts/<name>/<version>.txt). */
  public record Prompts(
      @NotBlank @DefaultValue("v7") String research,
      @NotBlank @DefaultValue("v4") String aggregate,
      @NotBlank @DefaultValue("v2") String repairJson) {}

  /** Technical endpoints of the provider APIs (not secrets, not model choices). */
  public record Providers(@Valid @NotNull @DefaultValue Anthropic anthropic) {

    /** Anthropic Messages API. */
    public record Anthropic(@NotBlank @DefaultValue("https://api.anthropic.com") String baseUrl) {}
  }

  /**
   * Token validation (Keycloak, docs/06-security.md). The defaults fit the local Keycloak of
   * docker-compose.yml; production sets issuer and key URL (roadmap step 20b).
   *
   * @param issuer {@code iss} of the access tokens, the public address of the realm
   * @param jwkSetUri where the app fetches the signing keys; {@code null} derives it from the
   *     issuer. In production Keycloak is reached inside the Docker network, not via the public
   *     issuer address
   * @param audience required {@code aud} of the access tokens
   * @param clockSkew tolerance for {@code exp} and {@code nbf}
   */
  public record Auth(
      @NotBlank @DefaultValue("http://localhost:8180/realms/newsdigest") String issuer,
      String jwkSetUri,
      @NotBlank @DefaultValue("newsdigest-api") String audience,
      @NotNull @DefaultValue("30s") Duration clockSkew) {

    /** The key URL, by default the certificate endpoint of the realm. */
    public String effectiveJwkSetUri() {
      return jwkSetUri == null || jwkSetUri.isBlank()
          ? issuer + "/protocol/openid-connect/certs"
          : jwkSetUri;
    }
  }

  /**
   * Where secrets come from (ADR-015).
   *
   * @param source {@code environment} (default, locally from {@code .env}) or {@code aws} (AWS
   *     Secrets Manager, profile {@code prod})
   * @param cacheTtl how long a secret read from AWS Secrets Manager is kept in memory; a rotated
   *     key takes effect after this time without a restart
   */
  public record Secrets(
      @NotNull @DefaultValue("environment") SecretSource source,
      @NotNull @DefaultValue("15m") Duration cacheTtl) {

    /** Source of the secrets. */
    public enum SecretSource {
      ENVIRONMENT,
      AWS
    }
  }

  /** URL check defaults. */
  public record UrlCheck(
      @NotNull @DefaultValue("5s") Duration timeout,
      @Min(0) @DefaultValue("3") int maxRedirects,
      @Min(1) @DefaultValue("5") int maxConcurrentChecks) {}

  /** Budget defaults in USD. */
  public record Budget(
      @NotNull @DecimalMin("0") @DefaultValue("10") BigDecimal monthlyLimitUsd,
      @Min(1) @Max(100) @DefaultValue("80") int warnPercent) {}

  /** Process engine defaults. */
  public record Process(
      @NotBlank @DefaultValue("R3/PT5M") String externalTaskRetryCycle,
      @NotNull @DefaultValue("30d") Duration historyTimeToLive,
      @NotNull @DefaultValue("20m") Duration jobLockTime,
      @NotNull @DefaultValue("3m") Duration shutdownTimeout) {}

  /** PDF rendering defaults. Gotenberg is only reachable in the internal Docker network. */
  public record Render(
      @NotBlank @DefaultValue("http://localhost:3000") String gotenbergUrl,
      @NotNull @DefaultValue("30s") Duration gotenbergTimeout,
      @Min(0) @DefaultValue("1") int shortenAttempts) {}

  /** Output defaults. Sender and operator addresses come only from environment variables. */
  public record Output(
      @NotNull @DefaultValue("en") Locale language,
      @Min(1) @DefaultValue("4") int minTopicCards,
      @Min(1) @DefaultValue("6") int maxTopicCards,
      /** Upper limit for headings in the digest (prompt and shortening before rendering). */
      @Min(10) @DefaultValue("60") int maxHeadingChars,
      /** Upper limit for texts in the digest (prompt and shortening before rendering). */
      @Min(20) @DefaultValue("320") int maxTextChars,
      @NotBlank @DefaultValue("[News Digest] {topic} – {date}") String mailSubjectPattern) {}

  /**
   * Mail addresses of the app; only from environment variables ({@code NEWSDIGEST_MAIL_FROM},
   * {@code NEWSDIGEST_MAIL_OPERATOR}), never in code or migrations (golden rule 9). The app does
   * not start without them.
   */
  public record Mail(@NotBlank @Email String from, @NotBlank @Email String operator) {}

  /**
   * Storage of the rendered PDFs (ADR-015).
   *
   * @param type {@code local} (default, local directory) or {@code s3} (private S3 bucket, profile
   *     {@code prod})
   * @param localDirectory base directory for {@code local}; the key {@code runs/<runId>/digest.pdf}
   *     is resolved in it
   * @param s3Bucket bucket for {@code s3}; required then
   */
  public record Storage(
      @NotNull @DefaultValue("local") StorageType type,
      @NotBlank @DefaultValue("data/pdfs") String localDirectory,
      String s3Bucket) {

    /** Kind of storage. */
    public enum StorageType {
      LOCAL,
      S3
    }

    @AssertTrue(message = "newsdigest.storage.s3-bucket must be set for storage type s3")
    public boolean isS3BucketSetForS3() {
      return type != StorageType.S3 || (s3Bucket != null && !s3Bucket.isBlank());
    }
  }

  /**
   * AWS settings (ADR-015). Credentials are not configured: the SDK takes them from its default
   * chain, on the EC2 instance from the instance role.
   *
   * @param region region of Secrets Manager and S3
   */
  public record Aws(@NotBlank @DefaultValue("eu-central-1") String region) {}

  /** Retention periods. */
  public record Retention(
      @NotNull @DefaultValue("90d") Period rawResponse, @NotNull @DefaultValue("2y") Period runs) {}

  /** REST API defaults. */
  public record Api(
      @Min(1) @DefaultValue("20") int defaultPageSize,
      @Min(1) @DefaultValue("100") int maxPageSize) {}

  /**
   * Manual prompt evaluation with real APIs (profile {@code eval}, docs/10-tests.md).
   *
   * @param topics names of the topics to run; they are configured in the database like any topic
   * @param runTimeout how long to wait for the end of one run
   * @param outputDirectory results go to {@code <outputDirectory>/<prompt-version>/}
   */
  public record Eval(
      @NotNull @DefaultValue({}) List<String> topics,
      @NotNull @DefaultValue("15m") Duration runTimeout,
      @NotBlank @DefaultValue("data/eval") String outputDirectory) {}
}
