package gg.fotia.cosmetic.integration.model;

import gg.fotia.fotiamodel.api.EquipmentAnchor;
import gg.fotia.fotiamodel.api.ModelPoint;
import gg.fotia.fotiamodel.api.ModelTransform;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

record ModelCosmeticSettings(boolean enabled,int updateTicks,int rescanTicks,Path directory,Map<String,Map<String,Part>> cosmetics) {
    record Part(String model,EquipmentAnchor anchor,ModelTransform transform,String animation,boolean loop,double speed) {}
    static ModelCosmeticSettings load(Path root) throws IOException {
        var yaml=new YamlConfiguration();try(var reader=Files.newBufferedReader(root.resolve("fotiamodel.yml"),StandardCharsets.UTF_8)){yaml.load(reader);}catch(org.bukkit.configuration.InvalidConfigurationException error){throw new IOException(error);}
        Path directory=root.resolve(yaml.getString("models-directory","models")).normalize();if(!directory.startsWith(root.normalize()))throw new IllegalArgumentException("FotiaModel model directory must stay inside plugin data directory");
        Files.createDirectories(directory);var result=new LinkedHashMap<String,Map<String,Part>>();var cosmetics=yaml.getConfigurationSection("cosmetics");
        if(cosmetics!=null)for(String id:cosmetics.getKeys(false)) {
            var definition=cosmetics.getConfigurationSection(id);if(definition==null)throw new IllegalArgumentException("Invalid model cosmetic: "+id);
            var parts=definition.getConfigurationSection("parts");if(parts==null)throw new IllegalArgumentException("Missing model parts: "+id);
            var compiled=new LinkedHashMap<String,Part>();
            for(String name:parts.getKeys(false)) {
                if(!name.matches("[a-zA-Z0-9_.-]{1,48}")||compiled.size()>=16)throw new IllegalArgumentException("Invalid model part: "+name);
                var part=parts.getConfigurationSection(name);if(part==null)throw new IllegalArgumentException("Invalid model part: "+name);
                String model=part.getString("model","");if(!model.matches("[a-z0-9_./-]{1,160}"))throw new IllegalArgumentException("Invalid model ID: "+model);
                var anchor=EquipmentAnchor.valueOf(part.getString("anchor","BODY").toUpperCase(Locale.ROOT));
                var transform=new ModelTransform(point(part,"offset"),point(part,"rotation"),part.getDouble("scale",1));
                double speed=part.getDouble("speed",1);if(!Double.isFinite(speed)||speed<=0||speed>16)throw new IllegalArgumentException("Invalid animation speed");
                compiled.put(name,new Part(model,anchor,transform,part.getString("animation",""),part.getBoolean("loop",true),speed));
            }
            if(compiled.isEmpty())throw new IllegalArgumentException("Empty model parts: "+id);result.put(id,Map.copyOf(compiled));
        }
        return new ModelCosmeticSettings(yaml.getBoolean("enabled",true),Math.clamp(yaml.getInt("update-ticks",10),1,100), Math.clamp(yaml.getInt("rescan-ticks", 100), 10, 1200), directory,Map.copyOf(result));
    }
    private static ModelPoint point(ConfigurationSection node,String key) {
        List<Double> values=node.getDoubleList(key);if(values.isEmpty()&&!node.contains(key))return ModelPoint.ZERO;
        if(values.size()!=3)throw new IllegalArgumentException("Model "+key+" must contain 3 numbers");return new ModelPoint(values.get(0),values.get(1),values.get(2));
    }
}
