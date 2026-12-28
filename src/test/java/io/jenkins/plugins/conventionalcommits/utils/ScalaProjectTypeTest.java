package io.jenkins.plugins.conventionalcommits.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.github.zafarkhaja.semver.Version;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ScalaProjectTypeTest {
  @Rule public final TemporaryFolder folder = new TemporaryFolder();

  private final ScalaProjectType scala = new ScalaProjectType();

  private Path write(String name, String content) throws IOException {
    Path file = folder.getRoot().toPath().resolve(name);
    Files.createDirectories(file.getParent());
    return Files.write(file, content.getBytes(StandardCharsets.UTF_8));
  }

  @Test
  public void readsProjectVersionOnlyForScalaBuilds() throws IOException {
    File root = folder.getRoot();
    write("build.properties", "# version=9.0.0\nversion=1.2.3-rc.1+42\n");
    assertFalse(scala.check(root));
    folder.newFile("build.sbt");
    assertTrue(scala.check(root));
    assertEquals("1.2.3-rc.1+42", scala.getCurrentVersion(root, null).toString());
  }

  @Test
  public void updatesOnlyTheProjectVersion() throws IOException {
    folder.newFile("build.sbt");
    String before = "sbt.version=1.9.0\r\n# version=old\r\n  version = 1.2.3  \r\nname=café";
    Path file = write("project/build.properties", before);
    assertTrue(scala.check(folder.getRoot()));
    scala.writeVersion(folder.getRoot(), Version.valueOf("2.0.0-beta+7"), null);
    assertEquals(before.replace("1.2.3", "2.0.0-beta+7"),
        new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
  }

  @Test
  public void prefersRootPropertiesWhenBothFilesExist() throws IOException {
    folder.newFile("build.sbt");
    write("build.properties", "version: 1.2.3");
    Path nested = write("project/build.properties", "version=4.5.6\n");
    assertEquals("1.2.3", scala.getCurrentVersion(folder.getRoot(), null).toString());
    scala.writeVersion(folder.getRoot(), Version.valueOf("1.3.0"), null);
    assertEquals("1.3.0", scala.getCurrentVersion(folder.getRoot(), null).toString());
    assertEquals("version=4.5.6\n", new String(Files.readAllBytes(nested), StandardCharsets.UTF_8));
  }

  @Test
  public void ignoresBuildToolVersion() throws IOException {
    folder.newFile("build.sbt");
    write("project/build.properties", "sbt.version=1.9.0\n");
    assertFalse(scala.check(folder.getRoot()));
  }

  @Test
  public void rejectsAmbiguousUpdatesWithoutChangingTheFile() throws IOException {
    String before = "version=1.0.0\nversion=1.1.0\n";
    Path file = write("build.properties", before);
    try {
      scala.writeVersion(folder.getRoot(), Version.valueOf("2.0.0"), null);
      fail("Expected duplicate versions to be rejected");
    } catch (IOException expected) {
      assertEquals(before, new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
    }
  }
}
