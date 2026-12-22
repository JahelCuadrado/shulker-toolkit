package com.einsteinmods.shulkertoolkit.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.einsteinmods.shulkertoolkit.core.ServerPolicy;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerPolicyFileTest {
  private static final String ENDER_PREVIEW_OFF_JSON =
      """
      {
        "schemaVersion": 1,
        "allowEnderPreview": false
      }
      """;

  private static final String CRAFT_FROM_BOXES_OFF_JSON =
      """
      {
        "schemaVersion": 1,
        "allowCraftFromBoxes": false
      }
      """;

  private static JsonConfigFile<ServerPolicyFile> file(Path directory) {
    return new JsonConfigFile<>(
        directory.resolve(ServerPolicyFile.FILE_NAME),
        ServerPolicyFile.class,
        ServerPolicyFile.DEFAULTS);
  }

  @Test
  void missingFileIsWrittenWithEverythingAllowed(@TempDir Path directory) {
    assertEquals(ServerPolicy.UNRESTRICTED, file(directory).load().toPolicy());
    assertEquals(ServerPolicy.UNRESTRICTED, file(directory).load().toPolicy());
  }

  @Test
  void missingFlagsAreAllowedAndFalseFlagsForbid(@TempDir Path directory) throws IOException {
    Files.writeString(
        directory.resolve(ServerPolicyFile.FILE_NAME),
        ENDER_PREVIEW_OFF_JSON,
        StandardCharsets.UTF_8);

    assertEquals(
        new ServerPolicy(true, true, true, false, true, true), file(directory).load().toPolicy());
  }

  @Test
  void craftFromBoxesCanBeForbidden(@TempDir Path directory) throws IOException {
    Files.writeString(
        directory.resolve(ServerPolicyFile.FILE_NAME),
        CRAFT_FROM_BOXES_OFF_JSON,
        StandardCharsets.UTF_8);

    assertFalse(file(directory).load().toPolicy().allowCraftFromBoxes());
  }

  /** A restriction, unlike the {@code allow} flags: a file without it, or with null, is off. */
  @Test
  void silkTouchPickaxeIsRequiredOnlyWhenTrue(@TempDir Path directory) throws IOException {
    Path path = directory.resolve(ServerPolicyFile.FILE_NAME);
    Files.writeString(path, ENDER_PREVIEW_OFF_JSON, StandardCharsets.UTF_8);
    assertFalse(file(directory).load().toPolicy().requireSilkTouchPickaxe());

    Files.writeString(
        path, "{\"schemaVersion\": 1, \"requireSilkTouchPickaxe\": null}", StandardCharsets.UTF_8);
    assertFalse(file(directory).load().toPolicy().requireSilkTouchPickaxe());

    Files.writeString(
        path, "{\"schemaVersion\": 1, \"requireSilkTouchPickaxe\": true}", StandardCharsets.UTF_8);
    assertTrue(file(directory).load().toPolicy().requireSilkTouchPickaxe());
    assertTrue(file(directory).load().toPolicy().allowTransfer());
  }

  @Test
  void savedPolicyLoadsBack(@TempDir Path directory) {
    ServerPolicy policy =
        new ServerPolicy(false, true, false, true, false, true, true, true, false, true);
    file(directory).save(ServerPolicyFile.from(policy));

    assertEquals(policy, file(directory).load().toPolicy());
  }
}
