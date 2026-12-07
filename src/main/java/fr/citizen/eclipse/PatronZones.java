package fr.citizen.eclipse;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Bâtiments d'entreprises recensés par Citizen Patron (world/citizenpatron/zones.json).
 * Aucune dépendance au mod : on lit simplement son fichier, relu dès qu'il change.
 * Aucun monstre n'apparaît dans ces bâtiments (ni ceux de l'éclipse, ni les monstres naturels).
 */
public final class PatronZones {
    private PatronZones() {}

    private record Box(String dim, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        boolean contains(String d, int x, int y, int z, int margin) {
            return dim.equals(d) && x >= minX - margin && x <= maxX + margin && y >= minY - margin && y <= maxY + margin
                    && z >= minZ - margin && z <= maxZ + margin;
        }
    }

    private static volatile List<Box> boxes = List.of();
    private static Path file;
    private static long lastMtime = -1;
    private static long lastCheck = 0;

    public static void init(MinecraftServer server) {
        file = server.getWorldPath(LevelResource.ROOT).resolve("citizenpatron").resolve("zones.json");
        lastMtime = -1;
        refresh(true);
    }

    /** Relit le fichier s'il a changé (au plus toutes les 5 s). */
    private static void refresh(boolean force) {
        long now = System.currentTimeMillis();
        if (!force && now - lastCheck < 5000) return;
        lastCheck = now;
        if (file == null) return;
        try {
            if (!Files.exists(file)) {
                if (!boxes.isEmpty()) boxes = List.of();
                lastMtime = -1;
                return;
            }
            long mtime = Files.getLastModifiedTime(file).toMillis();
            if (mtime == lastMtime) return;
            lastMtime = mtime;
            JsonElement root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            List<Box> list = new ArrayList<>();
            if (root != null && root.isJsonArray()) {
                for (JsonElement el : (JsonArray) root) {
                    if (!el.isJsonObject()) continue;
                    JsonObject o = el.getAsJsonObject();
                    if (!o.has("dimension")) continue;
                    list.add(new Box(o.get("dimension").getAsString(),
                            o.get("minX").getAsInt(), o.get("minY").getAsInt(), o.get("minZ").getAsInt(),
                            o.get("maxX").getAsInt(), o.get("maxY").getAsInt(), o.get("maxZ").getAsInt()));
                }
            }
            boxes = List.copyOf(list);
            CitizenEclipse.LOGGER.info("[Eclipse] {} bâtiment(s) d'entreprise Citizen Patron protégé(s) des monstres", list.size());
        } catch (Exception e) {
            CitizenEclipse.LOGGER.warn("[Eclipse] Lecture des bâtiments Citizen Patron impossible : {}", e.toString());
        }
    }

    /** La position est-elle dans un bâtiment d'entreprise (avec une marge de 2 blocs pour les murs) ? */
    public static boolean inside(Level level, BlockPos pos) {
        refresh(false);
        List<Box> list = boxes;
        if (list.isEmpty()) return false;
        String dim = level.dimension().location().toString();
        for (Box b : list) if (b.contains(dim, pos.getX(), pos.getY(), pos.getZ(), 2)) return true;
        return false;
    }

    public static int count() {
        refresh(false);
        return boxes.size();
    }
}
