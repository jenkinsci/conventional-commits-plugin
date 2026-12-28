package io.jenkins.plugins.conventionalcommits.utils;

import com.github.zafarkhaja.semver.Version;
import io.jenkins.plugins.conventionalcommits.process.ProcessHelper;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Scala builds that store their project version separately from sbt.version. */
public class ScalaProjectType extends ProjectType {
  private static final Pattern VERSION =
      Pattern.compile("(?m)^[ \t]*version[ \t]*[=:][ \t]*(\\S+)[ \t]*$");

  private Path properties(File directory) {
    Path root = directory.toPath().resolve("build.properties");
    return Files.isRegularFile(root) ? root : directory.toPath().resolve("project/build.properties");
  }

  @Override
  public boolean check(File directory) {
    if (!new File(directory, "build.sbt").isFile()) {
      return false;
    }
    Path file = properties(directory);
    if (!Files.isRegularFile(file)) {
      return false;
    }
    try (Stream<String> lines = Files.lines(file)) {
      return lines.anyMatch(line -> VERSION.matcher(line).matches());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private MatchResult findVersion(String content) throws IOException {
    Matcher matcher = VERSION.matcher(content);
    if (!matcher.find()) {
      throw new IOException("Missing version in build.properties");
    }
    MatchResult version = matcher.toMatchResult();
    if (matcher.find()) {
      throw new IOException("Multiple version properties in build.properties");
    }
    return version;
  }

  @Override
  public Version getCurrentVersion(File directory, ProcessHelper processHelper) throws IOException {
    String content = new String(Files.readAllBytes(properties(directory)), StandardCharsets.UTF_8);
    return Version.valueOf(findVersion(content).group(1));
  }

  @Override
  public void writeVersion(File directory, Version nextVersion, ProcessHelper processHelper)
      throws IOException {
    Path file = properties(directory);
    String content = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    MatchResult version = findVersion(content);
    String updated = content.substring(0, version.start(1)) + nextVersion
        + content.substring(version.end(1));
    Path parent = file.toAbsolutePath().getParent();
    if (parent == null) {
      throw new IOException("Cannot determine the parent directory of " + file);
    }
    Path temp = Files.createTempFile(parent, "build", ".tmp");
    try {
      Files.write(temp, updated.getBytes(StandardCharsets.UTF_8));
      Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(temp);
    }
  }
}
