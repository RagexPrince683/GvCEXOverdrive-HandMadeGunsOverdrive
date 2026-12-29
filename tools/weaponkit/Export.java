import com.google.gson.*;
import handmadeguns.animation.*;
import handmadeguns.client.modelLoader.blockbench.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.imageio.ImageIO;
import java.nio.file.Files;

/** Feed the offline viewer with the actual project parser and sampled animation channels. */
public final class Export {
    private static final Gson JSON = new Gson();

    private static void export(File project, BlockbenchProject model, AnimationDefinition animation, boolean authored) throws IOException {
        ImageIO.write(model.textures.get(0).image,"png",new File(project+".atlas.png"));
        if (authored) animation.validateParts(model.nodes.keySet());
        List<Object> bones = new ArrayList<>();
        Map<String,Object> clips = new LinkedHashMap<>();
        Set<String> names = new HashSet<>();
        for (BlockbenchProject.Node node : model.nodes.values()) {
            if (!names.add(node.name) && authored) throw new IOException("Duplicate bone " + node.name);
            for (BlockbenchProject.Face face : node.faces) {
                for (float[] pair : face.uv) for (float value : pair)
                    if (!Float.isFinite(value) || (authored && (value < 0 || value > 1))) throw new IOException("Invalid UV " + node.name);
            }
            bones.add(Arrays.asList(node.uuid, node.name, node.parent == null ? "" : node.parent.uuid,
                    BlockbenchTransform.point(node.origin, node.parent == null ? new double[3] : node.parent.origin),
                    BlockbenchTransform.rotation(node.rotation), node.visible ? node.faces : Collections.emptyList()));
        }
        for (AnimationClip clip : animation.clips.values()) {
            int frames = Math.max(1, (int)Math.ceil(clip.duration * 60));
            Map<String,Object> tracks = new LinkedHashMap<>();
            for (Map.Entry<String,AnimationTrack> entry : clip.tracks.entrySet()) {
                List<float[]> samples = new ArrayList<>();
                for (int i=0; i<=frames; i++) {
                    AnimationPose.Transform p = entry.getValue().sample(clip.duration*i/frames);
                    samples.add(new float[]{p.x,p.y,p.z,p.rx,p.ry,p.rz,p.sx,p.sy,p.sz});
                }
                tracks.put(entry.getKey(), samples);
            }
            clips.put(clip.name, Arrays.asList(clip.duration, frames, tracks));
        }
        try (Writer writer = new OutputStreamWriter(new FileOutputStream(project+".poses.json"), StandardCharsets.UTF_8)) {
            JSON.toJson(Arrays.asList(bones,clips,model.warnings),writer);
        }
        if (authored) System.out.println(project.getName()+" bones="+bones.size()+" clips="+clips.size()+" warnings="+model.warnings);
    }

    public static void main(String[] args) throws IOException {
        if (args[0].equals("--geometry")) {
            BlockbenchProject source = BedrockGeometryLoader.load(new File(args[1]),new File(args[2]));
            export(new File(args[3]),source,new AnimationDefinition(args[1], Collections.emptyMap()),false);
            return;
        }
        File directory = new File(args[0]);
        try (Reader stream = Files.newBufferedReader(new File(directory,"catalog.json").toPath(),StandardCharsets.UTF_8)) {
            for (JsonElement entry : JSON.fromJson(stream,JsonArray.class)) {
                JsonObject row = entry.getAsJsonObject();
                if (row.has("project")) {
                    File file = new File(directory,row.get("project").getAsString());
                    BlockbenchProject project = new BlockbenchProject(file,directory);
                    export(file,project,project.animations,true);
                } else if (row.has("original")) {
                    File output = new File(directory,row.get("original").getAsString());
                    JsonArray paths = row.getAsJsonArray("sources");
                    File geometry = new File(paths.get(0).getAsString());
                    File cache = new File(output+".poses.json");
                    boolean fresh = cache.isFile() && new File(output+".atlas.png").isFile();
                    for (JsonElement path : paths) {
                        File file = new File(path.getAsString());
                        fresh &= file.isFile() && file.lastModified() < cache.lastModified();
                    }
                    if (fresh && cache.lastModified() > new File(directory,"Export.class").lastModified()) continue;
                    if (paths.size()==1) {
                        BlockbenchProject project = new BlockbenchProject(geometry,geometry.getParentFile().getParentFile());
                        export(output,project,project.animations,false);
                    } else {
                        BlockbenchProject project = BedrockGeometryLoader.load(geometry,new File(paths.get(1).getAsString()));
                        BedrockAnimationLoader loader = new BedrockAnimationLoader(true);
                        AnimationDefinition definition = null;
                        for (int i=2; i<paths.size(); i++) {
                            AnimationDefinition next = loader.load(new File(paths.get(i).getAsString()));
                            definition = definition == null ? next : definition.withFallback(next);
                        }
                        if (definition == null) throw new IOException("Missing animation for "+geometry);
                        Set<String> ignored = new TreeSet<>();
                        definition = BedrockAnimationLoader.retainKnownParts(definition,project.nodes.keySet(),ignored);
                        if (!ignored.isEmpty()) project.warnings.add("External tracks: "+ignored);
                        export(output,project,definition,false);
                    }
                }
            }
        }
    }
}
