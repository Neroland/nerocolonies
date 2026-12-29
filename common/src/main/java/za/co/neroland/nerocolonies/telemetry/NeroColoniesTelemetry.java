package za.co.neroland.nerocolonies.telemetry;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;

import io.sentry.IScopes;
import io.sentry.Scope;
import io.sentry.Scopes;
import io.sentry.SentryClient;
import io.sentry.SentryOptions;
import io.sentry.UncaughtExceptionHandlerIntegration;
import io.sentry.SentryEvent;
import io.sentry.SentryLevel;
import io.sentry.protocol.Message;
import io.sentry.protocol.SentryException;
import io.sentry.protocol.SentryStackFrame;
import io.sentry.protocol.SentryStackTrace;

import za.co.neroland.nerolandcore.telemetry.RegistrationKnockOn;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.platform.Services;

/**
 * Crash/error reporting for NeroColonies via Sentry (EU ingest), built to satisfy both the
 * CurseForge moderation rule (external analytics must be disclosed and opt-out-able) and
 * POPIA/GDPR data-minimisation:
 *
 * <ul>
 *   <li><b>Opt-out:</b> gated on {@code telemetryEnabled} in {@link NeroColoniesConfig} (default ON,
 *       disclosed). Set it false to stop reporting (takes effect on restart).</li>
 *   <li><b>NeroColonies errors only:</b> {@code beforeSend} drops any event whose stack trace does
 *       not touch {@code za.co.neroland.nerocolonies}.</li>
 *   <li><b>No personal data:</b> {@code sendDefaultPii=false} (no IP), no server/host name, no user
 *       identity, no player names/UUIDs, no colony ownership or access-log data, and OS-account
 *       names are scrubbed from file paths. Remaining payload: stack trace,
 *       mod/MC/loader/OS/Java versions.</li>
 *   <li><b>Bounded volume:</b> per-session de-duplication plus a hard cap of
 *       {@value #MAX_EVENTS_PER_SESSION} events per game session.</li>
 * </ul>
 *
 * <p>{@link #init()} is called once per loader at bootstrap (from {@code NeroColoniesCommon.init()},
 * right after the config schema is registered) and reads loader facts through
 * {@link Services#PLATFORM}.
 */
public final class NeroColoniesTelemetry {

    /**
     * ============================ THE UNCONFIGURED-BUILD GUARD ============================
     * While {@link #DSN} equals this literal, every entry point below is a hard no-op:
     * {@link #init()} returns before touching the Sentry SDK, so <b>nothing is ever sent
     * anywhere</b> and no network connection is opened, regardless of the {@code telemetryEnabled}
     * config value.
     *
     * <p>A real NeroColonies Sentry project is now configured, so this branch is <b>dormant</b> in
     * shipped builds: telemetry is live and opt-out. <b>Do not remove the guard</b> — it is what
     * keeps a fork, a stripped build or a half-configured branch silent instead of crashing on SDK
     * init or reporting into somebody else's project.
     * ===================================================================================
     */
    private static final String PLACEHOLDER_DSN = "https://REPLACE-ME@sentry.invalid/0";

    /**
     * Sentry DSN — a public client key (write-only ingest), safe to ship in the jar. It grants
     * permission to SEND events and nothing else: it cannot read issues, and it identifies the
     * NeroColonies project, never a player. This is the real production DSN, so reporting is live
     * unless the player has opted out via {@code telemetryEnabled=false}.
     */
    private static final String DSN = "https://a78299dcdd327f6c5fc574aaab31930f@o4511183823241216.ingest.de.sentry.io/4511860057964624";

    /** Stack traces must contain this package for an event to be sent. */
    private static final String PACKAGE_MARKER = "za.co.neroland.nerocolonies";

    /** Hard cap on events per game session (data minimisation + noise control). */
    private static final int MAX_EVENTS_PER_SESSION = 10;

    /** Cap on how many mod ids are attached as crash context (payload bound). */
    private static final int MAX_MODS_REPORTED = 300;

    /** Masks OS-account names in Windows/macOS/Linux home-directory paths. */
    private static final Pattern USER_PATH =
            Pattern.compile("(?i)(?:[A-Z]:)?[/\\\\](?:Users|home)[/\\\\][^/\\\\\\s:;,'\"]+");

    /** UUID-shaped strings (a player or colony id in an exception message). */
    private static final Pattern UUID_TEXT = Pattern.compile(
            "(?i)\\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\b");

    private static volatile boolean active;

    /** This mod's own, non-global Sentry scopes; {@code null} until telemetry starts. */

    private static volatile IScopes scopes;

    /** The uncaught-exception integration bound to {@link #scopes}; never closed (process lifetime). */

    private static UncaughtExceptionHandlerIntegration uncaughtHandler;
    private static final AtomicInteger eventsSent = new AtomicInteger();
    private static final Set<String> seenFingerprints = ConcurrentHashMap.newKeySet();
    private static SentryLogAppender appender;

    private NeroColoniesTelemetry() {
    }

    /**
     * True only if the shipped DSN has been stripped back to the placeholder (fork / unconfigured
     * build), in which case telemetry stays wired but inert. False in released builds.
     */
    private static boolean dsnIsPlaceholder() {
        return PLACEHOLDER_DSN.equals(DSN);
    }

    /**
     * Called once per loader at bootstrap. Starts reporting iff a real DSN is configured AND the
     * player has not opted out ({@code telemetryEnabled=true}, the default). Dev (IDE) runs ALSO
     * report — so the developer can test error reporting end to end — but they are tagged
     * {@code environment=development} / {@code build=development} so they are trivially filtered
     * out of production metrics.
     */
    public static void init() {
        if (dsnIsPlaceholder()) {
            // No Sentry project configured: stay completely inert. Logged once at DEBUG so a
            // developer can see why no events arrive, without nagging players.
            NeroColoniesCommon.LOGGER.debug(
                    "[NeroColonies] Telemetry inert - no Sentry DSN configured in this build.");
            return;
        }
        if (!NeroColoniesConfig.isTelemetryEnabled()) {
            return;
        }
        start();
    }

    private static synchronized void start() {
        if (active) {
            return;
        }
        String modVersion = Services.PLATFORM.getModVersion();
        boolean dev = Services.PLATFORM.isDevelopmentEnvironment();
        SentryOptions options = new SentryOptions();
        options.setDsn(DSN);
        options.setRelease("nerocolonies@" + modVersion);
        // Dev/IDE runs report under a dedicated environment so they never mix with real releases.
        options.setEnvironment(dev ? "development" : environmentOf(modVersion));
        // POPIA/GDPR: never store the sender's IP address or identity.
        options.setSendDefaultPii(false);
        // The machine's hostname is identifying; never attach it.
        options.setAttachServerName(false);
        options.setEnableUncaughtExceptionHandler(true);
        // Release health: session lifecycle managed manually (started below, ended on JVM
        // shutdown). The session id is random per launch and is NOT linked across sessions.
        options.setEnableAutoSessionTracking(false);
        // No performance tracing: nothing in this mod opens a transaction, and a transaction would
        // bypass beforeSend's scrubbing.
        options.setTracesSampleRate(0.0D);
        options.setBeforeSend((event, hint) -> ForeignMixinFailure.matches(event)
                || RegistrationKnockOn.matches(event.getThrowable()) ? null : filterAndScrub(event));
        // Never the global hub: other mods' Sentry.init must not replace or silence this client.
        options.setEnableShutdownHook(false);
        IScopes own = isolatedScopes(options, "nerocolonies");
        scopes = own;
        own.configureScope(scope -> {
            scope.setTag("loader", Services.PLATFORM.getPlatformName().toLowerCase(Locale.ROOT));
            scope.setTag("mc_side", Services.PLATFORM.isClient() ? "client" : "dedicated_server");
            scope.setTag("build", dev ? "development" : "production");
            scope.setTag("mc_version", minecraftVersion());
            // Config values — surfaces crashes that only reproduce at non-default settings. These are
            // server/pack settings, never player data.
            scope.setTag("cfg_max_colonies_total",
                    Integer.toString(NeroColoniesConfig.MAX_COLONIES_TOTAL.get()));
            scope.setTag("cfg_claim_radius",
                    Integer.toString(NeroColoniesConfig.CLAIM_RADIUS.get()));
            scope.setTag("cfg_colonists_per_colony",
                    Integer.toString(NeroColoniesConfig.COLONISTS_PER_COLONY.get()));
            scope.setTag("cfg_colony_tick_interval",
                    Integer.toString(NeroColoniesConfig.COLONY_TICK_INTERVAL_TICKS.get()));
            // Loaded-mod list (public manifest ids + versions only) for mod-conflict triage.
            try {
                List<String> mods = Services.PLATFORM.getLoadedModIds();
                if (mods != null && !mods.isEmpty()) {
                    if (mods.size() > MAX_MODS_REPORTED) {
                        mods = mods.subList(0, MAX_MODS_REPORTED);
                    }
                    scope.setTag("mod_count", Integer.toString(mods.size()));
                    java.util.Map<String, Object> modContext = new java.util.HashMap<>();
                    modContext.put("count", mods.size());
                    modContext.put("ids", mods);
                    scope.setContexts("loaded_mods", modContext);
                }
            } catch (RuntimeException | LinkageError e) {
                // Mod list not available this early — skip it; the rest of the report is unaffected.
            }
        });
        // Manual release-health session for this play session; closed on a clean JVM shutdown.
        own.startSession();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                own.endSession();
                own.flush(2000L);
            } catch (RuntimeException ignored) {
                // best-effort flush on shutdown
            }
        }, "nerocolonies-sentry-shutdown"));
        if (appender == null) {
            appender = new SentryLogAppender();
            appender.start();
            ((org.apache.logging.log4j.core.Logger) LogManager.getRootLogger()).addAppender(appender);
        }
        active = true;
        NeroColoniesCommon.LOGGER.info(
                "[NeroColonies] Telemetry enabled (anonymous error reports, EU servers; opt out via "
                        + "telemetryEnabled=false in config/nerocolonies.properties).");
    }

    /**
     * The running Minecraft version, read from the loader's mod list (where "minecraft" is always
     * present) so we stay off version-specific vanilla version APIs. "unknown" if unavailable.
     */
    private static String minecraftVersion() {
        try {
            for (String mod : Services.PLATFORM.getLoadedModIds()) {
                if (mod.startsWith("minecraft ")) {
                    return mod.substring("minecraft ".length());
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // fall through to unknown
        }
        return "unknown";
    }

    /** Maps the mod version's release channel to a Sentry environment. */
    private static String environmentOf(String version) {
        String v = version.toLowerCase(Locale.ROOT);
        if (v.contains("-alpha")) {
            return "alpha";
        }
        if (v.contains("-beta")) {
            return "beta";
        }
        return "production";
    }

    static boolean isActive() {
        return active;
    }

    /** Most throwables {@link #touchesNeroColonies} inspects; a cause/suppressed graph can be cyclic or very wide. */
    static final int MAX_THROWABLES = 64;

    /**
     * True if any frame of the throwable (or its causes/suppressed) is NeroColonies code. Walks the graph
     * iteratively with an identity set, so a cycle (an exception suppressed by its own cause, as log4j and
     * some render mods produce) can never recurse without end.
     */
    static boolean touchesNeroColonies(Throwable root) {
        if (root == null) {
            return false;
        }
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        ArrayDeque<Throwable> queue = new ArrayDeque<>();
        queue.add(root);
        while (!queue.isEmpty() && seen.size() < MAX_THROWABLES) {
            Throwable t = queue.poll();
            if (!seen.add(t)) {
                continue;
            }
            for (StackTraceElement el : t.getStackTrace()) {
                if (el.getClassName().startsWith(PACKAGE_MARKER)) {
                    return true;
                }
            }
            Throwable cause = t.getCause();
            if (cause != null) {
                queue.add(cause);
            }
            for (Throwable s : t.getSuppressed()) {
                if (s != null) {
                    queue.add(s);
                }
            }
        }
        return false;
    }

    /** Capture an exception already known to touch NeroColonies code. */
    static void capture(Throwable t) {
        if (!active || t == null) {
            return;
        }
        IScopes target = scopes;
        if (target == null) {
            return;
        }
        target.captureException(t);
    }

    /** Capture a handled exception if it is still clearly from NeroColonies code. */
    public static void captureHandledException(Throwable t) {
        if (t != null && touchesNeroColonies(t)) {
            capture(t);
        }
    }

    /** Capture a handled exception with a non-identifying source label for triage. */
    public static void captureHandledException(Throwable t, String source, String operation) {
        if (!active || t == null || !touchesNeroColonies(t)) {
            return;
        }
        IScopes target = scopes;
        if (target == null) {
            return;
        }
        // captureException(Throwable, ScopeCallback): tags set inside withScope never reached the event.
        target.captureException(t, scope -> {
            scope.setTag("handled", "true");
            scope.setTag("source", source);
            scope.setExtra("operation", operation);
        });
    }

    /** Capture a (scrubbed, truncated) FATAL log line that names NeroColonies without a throwable. */
    static void captureMessage(String message) {
        if (!active) {
            return;
        }
        String scrubbed = scrub(message);
        if (scrubbed.length() > 4000) {
            scrubbed = scrubbed.substring(0, 4000) + "…[truncated]";
        }
        SentryEvent event = new SentryEvent();
        event.setLevel(SentryLevel.FATAL);
        Message msg = new Message();
        msg.setFormatted(scrubbed);
        event.setMessage(msg);
        IScopes target = scopes;
        if (target == null) {
            return;
        }
        target.captureEvent(event);
    }

    /**
     * The single privacy/noise gate every outgoing event passes through: keep only
     * NeroColonies-related events, de-duplicate, rate-limit, and scrub PII. Returning {@code null}
     * drops the event.
     */
    private static SentryEvent filterAndScrub(SentryEvent event) {
        if (!isNeroColoniesRelated(event)) {
            return null;
        }
        String fingerprint = fingerprintOf(event);
        if (!seenFingerprints.add(fingerprint)) {
            return null; // already reported this session
        }
        if (eventsSent.incrementAndGet() > MAX_EVENTS_PER_SESSION) {
            return null;
        }
        // POPIA/GDPR scrubbing: no user identity, no hostname, no OS-account names in paths.
        event.setUser(null);
        event.setServerName(null);
        List<SentryException> scrubExceptions = event.getExceptions();
        if (scrubExceptions != null) {
            for (SentryException ex : scrubExceptions) {
                String value = ex.getValue();
                if (value != null) {
                    ex.setValue(scrub(value));
                }
                SentryStackTrace st = ex.getStacktrace();
                List<SentryStackFrame> frames = st == null ? null : st.getFrames();
                if (frames != null) {
                    for (SentryStackFrame frame : frames) {
                        frame.setAbsPath(null);
                    }
                }
            }
        }
        Message message = event.getMessage();
        if (message != null && message.getFormatted() != null) {
            message.setFormatted(scrub(message.getFormatted()));
        }
        return event;
    }

    private static boolean isNeroColoniesRelated(SentryEvent event) {
        Throwable t = event.getThrowable();
        if (t != null && touchesNeroColonies(t)) {
            return true;
        }
        List<SentryException> exceptions = event.getExceptions();
        if (exceptions != null) {
            for (SentryException ex : exceptions) {
                SentryStackTrace st = ex.getStacktrace();
                List<SentryStackFrame> frames = st == null ? null : st.getFrames();
                if (frames == null) {
                    continue;
                }
                for (SentryStackFrame frame : frames) {
                    String module = frame.getModule();
                    if (module != null && module.startsWith(PACKAGE_MARKER)) {
                        return true;
                    }
                }
            }
        }
        Message message = event.getMessage();
        String formatted = message == null ? null : message.getFormatted();
        return formatted != null && formatted.contains(PACKAGE_MARKER);
    }

    private static String fingerprintOf(SentryEvent event) {
        StringBuilder sb = new StringBuilder();
        List<SentryException> exceptions = event.getExceptions();
        Message message = event.getMessage();
        if (exceptions != null) {
            for (SentryException ex : exceptions) {
                sb.append(ex.getType()).append('|');
                SentryStackTrace st = ex.getStacktrace();
                List<SentryStackFrame> frames = st == null ? null : st.getFrames();
                if (frames != null) {
                    for (SentryStackFrame frame : frames) {
                        String module = frame.getModule();
                        if (module != null && module.startsWith(PACKAGE_MARKER)) {
                            sb.append(module).append(':').append(frame.getLineno()).append('|');
                        }
                    }
                }
            }
        } else if (message != null) {
            String formatted = message.getFormatted();
            if (formatted != null) {
                sb.append(formatted, 0, Math.min(200, formatted.length()));
            }
        }
        return sb.toString();
    }

    /**
     * Replaces home-directory paths (which contain the OS account name) and UUID-shaped strings
     * (which could be a player id) with neutral markers.
     */
    static String scrub(String text) {
        if (text == null) {
            return null;
        }
        String noPaths = USER_PATH.matcher(text).replaceAll("/~");
        return UUID_TEXT.matcher(noPaths).replaceAll("<uuid>");
    }

    /**
     * Builds non-global scopes bound to their own {@link SentryClient}: nothing here reads or writes the static
     * {@code Sentry} hub, so another mod's {@code Sentry.init} cannot replace or silence this mod's client.
     * Package-private for tests.
     */
    static IScopes isolatedScopes(SentryOptions options, String creator) {
        // What Sentry.init would do for the options: start the executors it uses for lazy work and timers.
        options.activate();
        Scopes own = new Scopes(new Scope(options), new Scope(options), new Scope(options), creator);
        own.bindClient(new SentryClient(options));
        if (options.isEnableUncaughtExceptionHandler()) {
            // Chains to the previous default handler; kept for the life of the JVM, never closed.
            uncaughtHandler = new UncaughtExceptionHandlerIntegration();
            uncaughtHandler.register(own, options);
        }
        return own;
    }
}
