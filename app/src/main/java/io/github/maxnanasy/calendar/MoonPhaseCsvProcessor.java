package io.github.maxnanasy.calendar;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class MoonPhaseCsvProcessor {
    private static final Path DEFAULT_CSV_PATH = Path.of(
            "app",
            "src",
            "main",
            "res",
            "raw",
            "moon_phase_data_1700_2100.csv");
    private static final String MOON_PHASE_DATA_HEADER = "phase,instant_utc,source";

    private MoonPhaseCsvProcessor() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length > 1) {
            throw new IllegalArgumentException("Usage: MoonPhaseCsvProcessor [csv-file]");
        }

        Path csvPath = args.length == 1 ? Path.of(args[0]) : DEFAULT_CSV_PATH;
        LoadedMoonPhaseEvents events = load(csvPath);
        printTiming(events.getProcessingElapsed(), System.out);
    }

    public static LoadedMoonPhaseEvents load(Path csvPath) throws IOException {
        try (InputStream inputStream = Files.newInputStream(csvPath)) {
            return load(inputStream);
        }
    }

    public static LoadedMoonPhaseEvents load(InputStream inputStream) throws IOException {
        long processingStartNanos = System.nanoTime();
        MoonPhaseDataProcessingTiming timing = new MoonPhaseDataProcessingTiming();
        List<MoonPhaseEvent> events = new ArrayList<>();

        try (TimedLineReader reader = new TimedLineReader(inputStream, timing)) {
            String header = reader.readLine();
            check(MOON_PHASE_DATA_HEADER.equals(header),
                    "Expected moon phase data header " + MOON_PHASE_DATA_HEADER + " but found " + header);

            int lineNumber = 2;
            while (true) {
                String line = reader.readLine();
                if (line == null) {
                    break;
                }
                if (!line.isBlank()) {
                    MoonPhaseEvent event = parseMoonPhaseEvent(lineNumber, line, timing);
                    MoonPhaseEvent previousEvent = events.isEmpty() ? null : events.get(events.size() - 1);
                    long chronologicalValidationStartNanos = System.nanoTime();
                    try {
                        check(previousEvent == null || previousEvent.getInstant().compareTo(event.getInstant()) < 0,
                                "Moon phase data instants must be strictly increasing, but row " + lineNumber
                                        + " has " + event.getInstant() + " at or before "
                                        + (previousEvent == null ? null : previousEvent.getInstant()));
                    } finally {
                        timing.chronologicalValidationNanos += System.nanoTime() - chronologicalValidationStartNanos;
                    }
                    events.add(event);
                }
                lineNumber += 1;
            }
        }

        check(!events.isEmpty(), "Moon phase data is empty");
        return new LoadedMoonPhaseEvents(
                List.copyOf(events),
                timing.elapsed(new ElapsedTime(System.nanoTime() - processingStartNanos)));
    }

    private static MoonPhaseEvent parseMoonPhaseEvent(
            int lineNumber,
            String line,
            MoonPhaseDataProcessingTiming timing) {
        long columnParsingStartNanos = System.nanoTime();
        String[] columns;
        try {
            columns = line.split(",", -1);
            check(columns.length == 3,
                    "Expected 3 columns in moon phase data row " + lineNumber + " but found "
                            + columns.length + ": " + line);
            for (int columnIndex = 0; columnIndex < columns.length; columnIndex += 1) {
                columns[columnIndex] = columns[columnIndex].trim();
            }
        } finally {
            timing.columnParsingNanos += System.nanoTime() - columnParsingStartNanos;
        }

        long moonPhaseValidationStartNanos = System.nanoTime();
        try {
            validateMoonPhase(columns[0], lineNumber);
        } finally {
            timing.moonPhaseValidationNanos += System.nanoTime() - moonPhaseValidationStartNanos;
        }

        Instant instant;
        long instantParsingStartNanos = System.nanoTime();
        try {
            instant = parseMoonPhaseInstant(columns[1], lineNumber);
        } finally {
            timing.instantParsingNanos += System.nanoTime() - instantParsingStartNanos;
        }

        long sourceValidationStartNanos = System.nanoTime();
        try {
            check(!columns[2].isBlank(), "Missing source in moon phase data row " + lineNumber);
        } finally {
            timing.sourceValidationNanos += System.nanoTime() - sourceValidationStartNanos;
        }

        return new MoonPhaseEvent(instant);
    }

    private static void validateMoonPhase(String value, int lineNumber) {
        try {
            MoonPhase.valueOf(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "Unknown moon phase " + value + " in moon phase data row " + lineNumber,
                    exception);
        }
    }

    private static Instant parseMoonPhaseInstant(String value, int lineNumber) {
        try {
            return Instant.parse(value);
        } catch (RuntimeException exception) {
            throw new IllegalStateException(
                    "Invalid moon phase instant " + value + " in moon phase data row " + lineNumber,
                    exception);
        }
    }

    private static void printTiming(MoonPhaseDataProcessingElapsed elapsed, PrintStream output) {
        output.printf(Locale.US, "CSV file content loaded in %.2f ms%n",
                elapsed.getFileContentLoading().getMilliseconds());
        output.printf(Locale.US, "CSV columns parsed in %.2f ms%n",
                elapsed.getColumnParsing().getMilliseconds());
        output.printf(Locale.US, "CSV moon phases validated in %.2f ms%n",
                elapsed.getMoonPhaseValidation().getMilliseconds());
        output.printf(Locale.US, "CSV instants parsed in %.2f ms%n",
                elapsed.getInstantParsing().getMilliseconds());
        output.printf(Locale.US, "CSV sources validated in %.2f ms%n",
                elapsed.getSourceValidation().getMilliseconds());
        output.printf(Locale.US, "CSV chronology validated in %.2f ms%n",
                elapsed.getChronologicalValidation().getMilliseconds());
        output.printf(Locale.US, "CSV total processing took %.2f ms%n",
                elapsed.getTotalProcessing().getMilliseconds());
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }

    private static final class TimedLineReader implements AutoCloseable {
        private final BufferedReader reader;
        private final MoonPhaseDataProcessingTiming timing;

        TimedLineReader(InputStream inputStream, MoonPhaseDataProcessingTiming timing) {
            reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8));
            this.timing = timing;
        }

        String readLine() throws IOException {
            long readStartNanos = System.nanoTime();
            try {
                return reader.readLine();
            } finally {
                timing.fileContentLoadingNanos += System.nanoTime() - readStartNanos;
            }
        }

        @Override
        public void close() throws IOException {
            reader.close();
        }
    }

    private static final class MoonPhaseDataProcessingTiming {
        private long fileContentLoadingNanos;
        private long columnParsingNanos;
        private long moonPhaseValidationNanos;
        private long instantParsingNanos;
        private long sourceValidationNanos;
        private long chronologicalValidationNanos;

        MoonPhaseDataProcessingElapsed elapsed(ElapsedTime totalProcessing) {
            return new MoonPhaseDataProcessingElapsed(
                    new ElapsedTime(fileContentLoadingNanos),
                    new ElapsedTime(columnParsingNanos),
                    new ElapsedTime(moonPhaseValidationNanos),
                    new ElapsedTime(instantParsingNanos),
                    new ElapsedTime(sourceValidationNanos),
                    new ElapsedTime(chronologicalValidationNanos),
                    totalProcessing);
        }
    }

    private enum MoonPhase {
        NEW_MOON,
        FIRST_QUARTER,
        FULL_MOON,
        LAST_QUARTER,
    }
}

final class LoadedMoonPhaseEvents {
    private final List<MoonPhaseEvent> events;
    private final MoonPhaseDataProcessingElapsed processingElapsed;

    LoadedMoonPhaseEvents(List<MoonPhaseEvent> events, MoonPhaseDataProcessingElapsed processingElapsed) {
        this.events = events;
        this.processingElapsed = processingElapsed;
    }

    public List<MoonPhaseEvent> getEvents() {
        return events;
    }

    public MoonPhaseDataProcessingElapsed getProcessingElapsed() {
        return processingElapsed;
    }
}

final class MoonPhaseDataProcessingElapsed {
    private final ElapsedTime fileContentLoading;
    private final ElapsedTime columnParsing;
    private final ElapsedTime moonPhaseValidation;
    private final ElapsedTime instantParsing;
    private final ElapsedTime sourceValidation;
    private final ElapsedTime chronologicalValidation;
    private final ElapsedTime totalProcessing;

    MoonPhaseDataProcessingElapsed(
            ElapsedTime fileContentLoading,
            ElapsedTime columnParsing,
            ElapsedTime moonPhaseValidation,
            ElapsedTime instantParsing,
            ElapsedTime sourceValidation,
            ElapsedTime chronologicalValidation,
            ElapsedTime totalProcessing) {
        this.fileContentLoading = fileContentLoading;
        this.columnParsing = columnParsing;
        this.moonPhaseValidation = moonPhaseValidation;
        this.instantParsing = instantParsing;
        this.sourceValidation = sourceValidation;
        this.chronologicalValidation = chronologicalValidation;
        this.totalProcessing = totalProcessing;
    }

    public ElapsedTime getFileContentLoading() {
        return fileContentLoading;
    }

    public ElapsedTime getColumnParsing() {
        return columnParsing;
    }

    public ElapsedTime getMoonPhaseValidation() {
        return moonPhaseValidation;
    }

    public ElapsedTime getInstantParsing() {
        return instantParsing;
    }

    public ElapsedTime getSourceValidation() {
        return sourceValidation;
    }

    public ElapsedTime getChronologicalValidation() {
        return chronologicalValidation;
    }

    public ElapsedTime getTotalProcessing() {
        return totalProcessing;
    }
}

final class ElapsedTime {
    private static final double NANOSECONDS_PER_MILLISECOND = 1_000_000.0;
    private final long nanoseconds;

    ElapsedTime(long nanoseconds) {
        this.nanoseconds = nanoseconds;
    }

    public long getNanoseconds() {
        return nanoseconds;
    }

    public double getMilliseconds() {
        return nanoseconds / NANOSECONDS_PER_MILLISECOND;
    }
}

final class MoonPhaseEvent {
    private final Instant instant;

    MoonPhaseEvent(Instant instant) {
        this.instant = instant;
    }

    public Instant getInstant() {
        return instant;
    }
}
