package gg.fotia.cosmetic.gui.preview;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import java.nio.file.*;
import java.util.*;
import static gg.fotia.cosmetic.gui.preview.ModelMesh.*;

/** 只在后台读取外置模型配置；所有模型和纹理限定在 previews 目录内。 */
public record PreviewConfiguration(Path root, Path skin, Path stage, Map<String, Model> models) {
    public record Model(Path file, Path texture, Set<String> excluded, Point translation, Point rotation, Point scale) {}
    public static PreviewConfiguration load(Path folder) throws Exception {
        var yaml=new YamlConfiguration();yaml.load(folder.resolve("futureui-preview.yml").toFile());
        Path root=folder.resolve("previews").toAbsolutePath().normalize();Map<String,Model> models=new HashMap<>();
        ConfigurationSection entries=yaml.getConfigurationSection("models");
        if(entries!=null)for(String id:entries.getKeys(false)) {
            ConfigurationSection row=entries.getConfigurationSection(id);if(row==null)throw new IllegalArgumentException("Invalid preview model "+id);
            Path file=path(root,row.getString("file","")),texture=path(root,row.getString("texture",""));
            if((file==null)==(texture==null))throw new IllegalArgumentException("Preview must specify either file or texture: "+id);
            models.put(id,new Model(file,texture,Set.copyOf(row.getStringList("exclude-groups")),
                    point(row,"translation",0),point(row,"rotation",0),point(row,"scale",1)));
        }
        return new PreviewConfiguration(root,path(root,yaml.getString("fallback-skin","")),
                path(root,yaml.getString("stage-background","wardrobe-stage.png")),Map.copyOf(models));
    }
    private static Path path(Path root,String value) {
        if(value==null||value.isBlank())return null;Path path=root.resolve(value).normalize();
        if(!path.startsWith(root))throw new IllegalArgumentException("Preview path escapes previews directory");return path;
    }
    private static Point point(ConfigurationSection row,String key,double fallback) {
        List<?> a=row.getList(key);if(a==null)return new Point(fallback,fallback,fallback);
        if(a.size()!=3)throw new IllegalArgumentException("Preview "+key+" must contain 3 numbers");
        double[] v=new double[3];for(int i=0;i<3;i++){v[i]=Double.parseDouble(a.get(i).toString());if(!Double.isFinite(v[i])||Math.abs(v[i])>1024)throw new IllegalArgumentException("Invalid preview transform");}
        if(key.equals("scale")&&(v[0]==0||v[1]==0||v[2]==0))throw new IllegalArgumentException("Preview scale must be nonzero");
        return new Point(v[0],v[1],v[2]);
    }
}
