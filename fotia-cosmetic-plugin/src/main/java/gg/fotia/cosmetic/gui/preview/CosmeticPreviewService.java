package gg.fotia.cosmetic.gui.preview;

import gg.fotia.futureui.api.RasterImage;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.Logger;
import javax.imageio.ImageIO;
import static gg.fotia.cosmetic.gui.preview.ModelMesh.*;

/** 有界后台队列和 LRU 快照缓存；关闭后不留下下载任务或线程。 */
public final class CosmeticPreviewService implements AutoCloseable {
    public record Request(String skinUrl, boolean slim, List<String> models, boolean weapon, double yaw, int width, int height, boolean stage) {
        public Request { models=List.copyOf(models);if(width<1||height<1||width>192||height>192)throw new IllegalArgumentException("Invalid preview dimensions"); }
        public Request(String skinUrl,boolean slim,List<String> models,boolean weapon,double yaw){this(skinUrl,slim,models,weapon,yaw,96,108,true);}
        public Request(String skinUrl,boolean slim,List<String> models,boolean weapon,double yaw,int width,int height){this(skinUrl,slim,models,weapon,yaw,width,height,false);}
    }
    public record Result(RasterImage image, boolean available, boolean fallbackSkin, boolean partial) {}
    private final ThreadPoolExecutor worker;
    private final Path folder;
    private final Logger log;
    private final Map<Request,CompletableFuture<Result>> cache=new LinkedHashMap<>(32,.75f,true);
    private final Map<String,BufferedImage> skins=new LinkedHashMap<>();
    private final Map<String,List<Face>> models=new LinkedHashMap<>(64,.75f,true);
    private PreviewConfiguration config;
    private BufferedImage stage;
    public CosmeticPreviewService(Path folder,Logger log) {
        this.folder=folder;this.log=log;
        worker=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(64),task->{Thread thread=new Thread(task,"FotiaCosmetic-preview");thread.setDaemon(true);return thread;},new ThreadPoolExecutor.AbortPolicy());
    }
    public synchronized CompletableFuture<Result> request(Request request) {
        CompletableFuture<Result> existing=cache.get(request);if(existing!=null)return existing;
        CompletableFuture<Result> future;
        try { future=CompletableFuture.supplyAsync(()->render(request),worker); }
        catch(RejectedExecutionException busy) { return CompletableFuture.completedFuture(new Result(null,false,true,true)); }
        cache.put(request,future);
        while(cache.size()>128)cache.remove(cache.keySet().iterator().next());
        return future;
    }
    private Result render(Request request) {
        try {
            if(config==null)config=PreviewConfiguration.load(folder);
            var scene=new ArrayList<Face>();boolean fallback=false,partial=false;
            if(!request.weapon()) {
                BufferedImage skin=skin(request.skinUrl());fallback=skin==null;
                if(skin==null)skin=config.skin()==null?ModelMesh.mannequin():image(config.skin());
                scene.addAll(ModelMesh.player(skin,request.slim()));
            }
            for(String id:request.models()) {
                PreviewConfiguration.Model model=config.models().get(id);if(model==null){partial=true;continue;}
                List<Face> mesh=models.get(id);
                if(mesh==null) {
                    mesh=model.file()!=null?BlockbenchModelLoader.load(model.file(),model.excluded(),model.translation(),model.rotation(),model.scale()):sprite(image(model.texture()),model);
                    models.put(id,mesh);
                    while(models.size()>64)models.remove(models.keySet().iterator().next());
                }
                scene.addAll(mesh);
            }
            RasterImage rendered;
            if (request.stage() && config.stage()!=null && request.width()>24 && request.height()>24) {
                if (stage==null) stage=image(config.stage());
                var model=PixelModelRenderer.render(scene,request.width()-24,request.height()-20,request.yaw());
                rendered=PreviewStage.compose(stage,model,request.width(),request.height());
            } else rendered=PixelModelRenderer.render(scene,request.width(),request.height(),request.yaw());
            return new Result(rendered,!scene.isEmpty(),fallback,partial);
        } catch(Exception error) {
            log.warning("时装预览无法生成: "+error.getMessage());return new Result(null,false,true,true);
        }
    }
    private BufferedImage skin(String url) {
        if(url==null||url.isBlank())return null;
        if(skins.containsKey(url))return skins.get(url);
        BufferedImage image=null;
        try {
            URI uri=URI.create(url);
            if(!Set.of("https","http").contains(uri.getScheme())||!"textures.minecraft.net".equalsIgnoreCase(uri.getHost()))return null;
            URLConnection connection=uri.toURL().openConnection();connection.setConnectTimeout(2500);connection.setReadTimeout(2500);
            try(InputStream in=connection.getInputStream()) {
                byte[] bytes=in.readNBytes(262145);if(bytes.length>262144)throw new IOException("Skin image exceeds limit");
                image=ImageIO.read(new ByteArrayInputStream(bytes));
            }
            if(image==null||image.getWidth()!=64||!Set.of(32,64).contains(image.getHeight()))image=null;
        } catch(Exception ignored) { }
        if(skins.size()>=128)skins.remove(skins.keySet().iterator().next());skins.put(url,image);return image;
    }
    private static BufferedImage image(Path path) throws IOException {
        if(Files.size(path)>4_000_000)throw new IOException("Preview texture exceeds 4 MB");
        BufferedImage image=ImageIO.read(path.toFile());
        if(image==null||image.getWidth()>1024||image.getHeight()>1024)throw new IOException("Invalid preview texture");return image;
    }
    private static List<Face> sprite(BufferedImage texture,PreviewConfiguration.Model model) {
        var faces=new ArrayList<Face>();
        faces.add(new Face(new Point(-8,16,-.5),new Point(8,16,-.5),new Point(8,0,-.5),new Point(-8,0,-.5),0,0,texture.getWidth(),texture.getHeight(),0,texture));
        faces.add(new Face(new Point(8,16,.5),new Point(-8,16,.5),new Point(-8,0,.5),new Point(8,0,.5),texture.getWidth(),0,0,texture.getHeight(),0,texture));
        return faces.stream().map(f->f.transform(p->{Point q=p.rotate(new Point(0,8,0),model.rotation());return new Point(q.x()*model.scale().x()+model.translation().x(),q.y()*model.scale().y()+model.translation().y(),q.z()*model.scale().z()+model.translation().z());})).toList();
    }
    @Override public synchronized void close() { worker.shutdownNow();cache.clear(); }
}
