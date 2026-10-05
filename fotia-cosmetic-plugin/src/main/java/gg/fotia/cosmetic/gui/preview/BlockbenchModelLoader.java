package gg.fotia.cosmetic.gui.preview;

import com.google.gson.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.UnaryOperator;
import javax.imageio.ImageIO;
import static gg.fotia.cosmetic.gui.preview.ModelMesh.*;

/** 读取 Blockbench 立方体与分组姿态；源模型仅位于服务器外置预览目录。 */
public final class BlockbenchModelLoader {
    private final Map<String,JsonObject> cubes=new HashMap<>(),groups=new HashMap<>();
    private final List<BufferedImage> textures=new ArrayList<>();
    private final List<Face> faces=new ArrayList<>();
    private final Set<String> excluded;
    private BlockbenchModelLoader(Set<String> excluded) { this.excluded=excluded; }
    public static List<Face> load(Path file, Set<String> excluded, Point translation, Point rotation, Point scale) throws Exception {
        if(Files.size(file)>8_000_000)throw new IllegalArgumentException("Preview model exceeds 8 MB");
        JsonObject model=JsonParser.parseString(Files.readString(file,StandardCharsets.UTF_8)).getAsJsonObject();
        BlockbenchModelLoader loader=new BlockbenchModelLoader(excluded);
        for(JsonElement value:model.getAsJsonArray("textures")) {
            JsonObject t=value.getAsJsonObject();String source=t.has("source")?t.get("source").getAsString():"";
            BufferedImage image;
            if(source.startsWith("data:image/png;base64,"))image=ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(source.substring(source.indexOf(',')+1))));
            else {
                String name=t.has("relative_path")&&!t.get("relative_path").isJsonNull()?t.get("relative_path").getAsString():t.get("name").getAsString();
                Path path=file.getParent().resolve(name).normalize();
                if(!path.startsWith(file.getParent()))throw new IllegalArgumentException("Preview texture escapes model folder");
                image=ImageIO.read(path.toFile());
            }
            if(image==null||image.getWidth()>1024||image.getHeight()>1024)throw new IllegalArgumentException("Invalid preview texture");
            loader.textures.add(image);
        }
        for(JsonElement e:model.getAsJsonArray("elements")){JsonObject cube=e.getAsJsonObject();loader.cubes.put(cube.get("uuid").getAsString(),cube);}
        if(model.has("groups"))for(JsonElement e:model.getAsJsonArray("groups")){JsonObject group=e.getAsJsonObject();loader.groups.put(group.get("uuid").getAsString(),group);}
        if(loader.cubes.size()>2048)throw new IllegalArgumentException("Too many preview cubes");
        UnaryOperator<Point> pose=p->{Point r=p.rotate(new Point(0,0,0),rotation);return new Point(r.x()*scale.x()+translation.x(),r.y()*scale.y()+translation.y(),r.z()*scale.z()+translation.z());};
        if(model.has("outliner"))for(JsonElement e:model.getAsJsonArray("outliner"))loader.visit(e,pose,0);
        else for(String id:loader.cubes.keySet())loader.visit(new JsonPrimitive(id),pose,0);
        return List.copyOf(loader.faces);
    }
    private void visit(JsonElement element, UnaryOperator<Point> parent, int depth) {
        if(depth>32)throw new IllegalArgumentException("Preview model nesting exceeds 32");
        if(element.isJsonObject()) {
            JsonObject node=element.getAsJsonObject(), group=groups.getOrDefault(node.has("uuid")?node.get("uuid").getAsString():"",node);
            if(excluded.contains(group.has("name")?group.get("name").getAsString():"")||group.has("export")&&!group.get("export").getAsBoolean())return;
            Point origin=vector(group,"origin",new Point(0,0,0)),rotation=vector(group,"rotation",new Point(0,0,0));
            for(JsonElement child:node.getAsJsonArray("children"))visit(child,p->parent.apply(p.rotate(origin,rotation)),depth+1);
            return;
        }
        JsonObject cube=cubes.get(element.getAsString());if(cube==null||cube.has("export")&&!cube.get("export").getAsBoolean())return;
        if(cube.has("type")&&!cube.get("type").getAsString().equals("cube"))throw new IllegalArgumentException("Preview supports cube models only");
        Point from=vector(cube,"from",new Point(0,0,0)),to=vector(cube,"to",from),origin=vector(cube,"origin",new Point(0,0,0)),rotation=vector(cube,"rotation",new Point(0,0,0));
        double inflate=cube.has("inflate")?cube.get("inflate").getAsDouble():0;
        from=new Point(from.x()-inflate,from.y()-inflate,from.z()-inflate);to=new Point(to.x()+inflate,to.y()+inflate,to.z()+inflate);
        for(var face:cube.getAsJsonObject("faces").entrySet()) {
            JsonObject spec=face.getValue().getAsJsonObject();if(!spec.has("texture")||spec.get("texture").isJsonNull())continue;
            int texture=spec.get("texture").getAsInt();if(texture<0||texture>=textures.size())continue;
            List<Point> p=vertices(from,to,face.getKey());JsonArray uv=spec.getAsJsonArray("uv");
            faces.add(new Face(p.get(0),p.get(1),p.get(2),p.get(3),uv.get(0).getAsDouble(),uv.get(1).getAsDouble(),uv.get(2).getAsDouble(),uv.get(3).getAsDouble(),spec.has("rotation")?spec.get("rotation").getAsInt():0,textures.get(texture)).transform(v->parent.apply(v.rotate(origin,rotation))));
        }
    }
    private static Point vector(JsonObject node,String key,Point fallback) {
        if(!node.has(key))return fallback;JsonArray a=node.getAsJsonArray(key);
        return new Point(a.get(0).getAsDouble(),a.get(1).getAsDouble(),a.get(2).getAsDouble());
    }
}
