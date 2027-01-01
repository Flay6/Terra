package terra.server.save;

import java.io.IOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import terra.server.save.SaveException.Problem;
import terra.shared.base.BaseState;
import terra.shared.base.BuildingType;
import terra.shared.base.Resource;
import terra.shared.base.Resources;
import terra.shared.world.MapNode;
import terra.shared.world.MapProgress;

/**
 * Geöffnete Welt auf der Festplatte: {@code world.json} für die Welt und je Spieler eine Datei unter
 * {@code characters}. Eine Sperre verhindert, dass zwei Programme dieselbe Welt beschreiben.
 */
public final class WorldFolder implements WorldStorage {
    static final String WORLD = "world.json";
    static final String CHARACTERS = "characters";
    static final String LOCK = "lock";
    static final int VERSION = 1;
    /**
     * Steigt, wenn aus demselben Seed eine andere Weltkarte entstünde. Die geschafften Knoten würden dann
     * nicht mehr passen.
     */
    static final int GENERATOR_VERSION = 1;
    private static final Logger LOG = System.getLogger(WorldFolder.class.getName());
    private static final long CLOSE_TIMEOUT_SECONDS = 20;

    /** Aufbau von {@code world.json}. */
    private record WorldFile(Integer generatorVersion, Long seed, Integer freeLevel, List<Integer> completed,
                             Map<String, Integer> buildings, Map<String, Long> resources, Integer clock) {
    }

    private final Path folder;
    private final FileChannel lock;
    private final WorldSave world;
    private final Queue<Boolean> results = new ConcurrentLinkedQueue<>();
    private final ExecutorService writer = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("terra-save").factory());

    private WorldFolder(Path folder, FileChannel lock, WorldSave world) {
        this.folder = folder;
        this.lock = lock;
        this.world = world;
    }

    static WorldFolder open(Path folder, WorldSave fresh) throws SaveException {
        FileChannel lock = lock(folder);
        try {
            WorldSave world = fresh;
            if (SaveFiles.exists(folder.resolve(WORLD))) {
                world = read(folder);
            } else if (Files.exists(folder.resolve(CHARACTERS))) {
                throw new SaveException(Problem.BROKEN, folder + ": " + WORLD + " fehlt", null);
            } else {
                writeWorld(folder, fresh);
            }
            return new WorldFolder(folder, lock, world);
        } catch (SaveException e) {
            release(lock);
            throw e;
        } catch (IOException e) {
            release(lock);
            throw new SaveException(Problem.NO_ACCESS, folder + " ist nicht beschreibbar", e);
        }
    }

    static FileChannel lock(Path folder) throws SaveException {
        FileChannel channel = null;
        try {
            Files.createDirectories(folder);
            channel = FileChannel.open(folder.resolve(LOCK), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            if (channel.tryLock() != null) {
                return channel;
            }
        } catch (OverlappingFileLockException e) {
            // Dieses Programm selbst hat die Welt schon offen.
        } catch (IOException e) {
            release(channel);
            throw new SaveException(Problem.NO_ACCESS, folder + " ist nicht beschreibbar", e);
        }
        release(channel);
        throw new SaveException(Problem.IN_USE, folder + " ist schon geöffnet", null);
    }

    private static void release(FileChannel channel) {
        if (channel != null) {
            try {
                channel.close();
            } catch (IOException e) {
                LOG.log(Level.WARNING, "Sperre ließ sich nicht freigeben", e);
            }
        }
    }

    static WorldSave read(Path folder) throws SaveException {
        return SaveFiles.read(folder.resolve(WORLD), VERSION, json -> {
            WorldFile file = SaveFiles.convert(json, WorldFile.class);
            if (file.generatorVersion() != GENERATOR_VERSION) {
                throw new IllegalArgumentException("Unbekannter Generator: " + file.generatorVersion());
            }
            List<Integer> levels = new ArrayList<>();
            for (BuildingType type : BuildingType.values()) {
                levels.add(file.buildings().get(type.id()));
            }
            Resources stock = Resources.NONE;
            for (Resource resource : Resource.values()) {
                stock = stock.with(resource, file.resources().get(resource.id()));
            }
            for (int node : file.completed()) {
                if (MapNode.levelOf(node) < 1 || MapNode.laneOf(node) >= MapNode.LANES) {
                    throw new IllegalArgumentException("Ungültiger Knoten: " + node);
                }
            }
            // Prüft nebenbei das Level.
            MapProgress progress = new MapProgress(file.freeLevel());
            return new WorldSave(file.seed(), progress.freeLevel(), file.completed(), new BaseState(levels, stock),
                    file.clock());
        });
    }

    private static void writeWorld(Path folder, WorldSave save) throws IOException {
        Map<String, Integer> buildings = new LinkedHashMap<>();
        for (BuildingType type : BuildingType.values()) {
            buildings.put(type.id(), save.base().level(type));
        }
        Map<String, Long> resources = new LinkedHashMap<>();
        for (Resource resource : Resource.values()) {
            resources.put(resource.id(), save.base().stock().get(resource));
        }
        SaveFiles.write(folder.resolve(WORLD), VERSION, new WorldFile(GENERATOR_VERSION, save.seed(),
                save.freeLevel(), save.completed(), buildings, resources, save.clock()));
    }

    /** Stand beim Öffnen. */
    public WorldSave world() {
        return world;
    }

    @Override
    public CharacterSave loadCharacter(UUID id) throws SaveException {
        Path file = characterFile(id);
        if (!SaveFiles.exists(file)) {
            return null;
        }
        return SaveFiles.read(file, VERSION, json -> {
            CharacterSave character = SaveFiles.convert(json, CharacterSave.class);
            if (!character.id().equals(id)) {
                throw new IllegalArgumentException("Falsche Kennung: " + character.id());
            }
            return character;
        });
    }

    @Override
    public void save(WorldSave save, Collection<CharacterSave> characters) {
        List<CharacterSave> copy = List.copyOf(characters);
        writer.execute(() -> {
            try {
                writeWorld(folder, save);
                Files.createDirectories(folder.resolve(CHARACTERS));
                for (CharacterSave character : copy) {
                    SaveFiles.write(characterFile(character.id()), VERSION, character);
                }
                results.add(true);
            } catch (IOException | RuntimeException e) {
                LOG.log(Level.ERROR, "Speichern fehlgeschlagen: " + folder, e);
                results.add(false);
            }
        });
    }

    @Override
    public Boolean pollResult() {
        return results.poll();
    }

    @Override
    public void close() {
        writer.shutdown();
        try {
            if (!writer.awaitTermination(CLOSE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                LOG.log(Level.ERROR, "Speichern dauert zu lange: " + folder);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        release(lock);
    }

    private Path characterFile(UUID id) {
        return folder.resolve(CHARACTERS).resolve(id + ".json");
    }
}
