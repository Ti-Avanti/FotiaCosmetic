package gg.fotia.cosmetic.gui.preview;

import java.awt.image.BufferedImage;
import java.util.*;
import java.util.function.UnaryOperator;

/** 预览计算使用的纯数据网格，不持有 Bukkit 实体或可变玩家对象。 */
public final class ModelMesh {
    private ModelMesh() {}
    public record Point(double x, double y, double z) {
        public Point rotate(Point origin, Point degrees) {
            double px=x-origin.x, py=y-origin.y, pz=z-origin.z;
            double a=Math.toRadians(degrees.x), b=Math.toRadians(degrees.y), c=Math.toRadians(degrees.z);
            double y1=py*Math.cos(a)-pz*Math.sin(a), z1=py*Math.sin(a)+pz*Math.cos(a);
            double x2=px*Math.cos(b)+z1*Math.sin(b), z2=-px*Math.sin(b)+z1*Math.cos(b);
            return new Point(x2*Math.cos(c)-y1*Math.sin(c)+origin.x, x2*Math.sin(c)+y1*Math.cos(c)+origin.y, z2+origin.z);
        }
    }
    public record Face(Point a, Point b, Point c, Point d, double u1, double v1, double u2, double v2,
                       int rotation, BufferedImage texture) {
        Face transform(UnaryOperator<Point> pose) { return new Face(pose.apply(a),pose.apply(b),pose.apply(c),pose.apply(d),u1,v1,u2,v2,rotation,texture); }
    }
    public static List<Point> vertices(Point from, Point to, String face) {
        double x=from.x,y=from.y,z=from.z,X=to.x,Y=to.y,Z=to.z;
        return switch(face) {
            case "north" -> List.of(new Point(X,Y,z),new Point(x,Y,z),new Point(x,y,z),new Point(X,y,z));
            case "south" -> List.of(new Point(x,Y,Z),new Point(X,Y,Z),new Point(X,y,Z),new Point(x,y,Z));
            case "east" -> List.of(new Point(X,Y,Z),new Point(X,Y,z),new Point(X,y,z),new Point(X,y,Z));
            case "west" -> List.of(new Point(x,Y,z),new Point(x,Y,Z),new Point(x,y,Z),new Point(x,y,z));
            case "up" -> List.of(new Point(x,Y,z),new Point(X,Y,z),new Point(X,Y,Z),new Point(x,Y,Z));
            case "down" -> List.of(new Point(x,y,Z),new Point(X,y,Z),new Point(X,y,z),new Point(x,y,z));
            default -> throw new IllegalArgumentException("Unknown model face: "+face);
        };
    }
    static void box(List<Face> out, Point from, Point to, int u, int v, BufferedImage texture, double inflate) {
        int w=(int)(to.x-from.x),h=(int)(to.y-from.y),d=(int)(to.z-from.z);
        Map<String,double[]> uv=Map.of("north",new double[]{u+d,v+d,u+d+w,v+d+h},
                "south",new double[]{u+d+w+d,v+d,u+d+w+d+w,v+d+h},"east",new double[]{u,v+d,u+d,v+d+h},
                "west",new double[]{u+d+w,v+d,u+d+w+d,v+d+h},"up",new double[]{u+d+w,v+d,u+d,v},
                "down",new double[]{u+d+w+w,v,u+d+w,v+d});
        Point f=new Point(from.x-inflate,from.y-inflate,from.z-inflate),t=new Point(to.x+inflate,to.y+inflate,to.z+inflate);
        uv.forEach((side,r)->{List<Point> p=vertices(f,t,side);out.add(new Face(p.get(0),p.get(1),p.get(2),p.get(3),r[0],r[1],r[2],r[3],0,texture));});
    }
    public static List<Face> player(BufferedImage skin, boolean slim) {
        var mesh=new ArrayList<Face>();
        box(mesh,new Point(-4,24,-4),new Point(4,32,4),0,0,skin,0);
        box(mesh,new Point(-4,24,-4),new Point(4,32,4),32,0,skin,.25);
        box(mesh,new Point(-4,12,-2),new Point(4,24,2),16,16,skin,0);
        box(mesh,new Point(-4,0,-2),new Point(0,12,2),0,16,skin,0);
        box(mesh,new Point(0,0,-2),new Point(4,12,2),skin.getHeight()>=64?16:0,skin.getHeight()>=64?48:16,skin,0);
        int arm=slim?3:4;
        box(mesh,new Point(-4-arm,12,-2),new Point(-4,24,2),40,16,skin,0);
        box(mesh,new Point(4,12,-2),new Point(4+arm,24,2),skin.getHeight()>=64?32:40,skin.getHeight()>=64?48:16,skin,0);
        if(skin.getHeight()>=64) {
            box(mesh,new Point(-4,12,-2),new Point(4,24,2),16,32,skin,.25);
            box(mesh,new Point(-4,0,-2),new Point(0,12,2),0,32,skin,.25);
            box(mesh,new Point(0,0,-2),new Point(4,12,2),0,48,skin,.25);
            box(mesh,new Point(-4-arm,12,-2),new Point(-4,24,2),40,32,skin,.25);
            box(mesh,new Point(4,12,-2),new Point(4+arm,24,2),48,48,skin,.25);
        }
        return mesh;
    }
    public static BufferedImage mannequin() {
        BufferedImage texture=new BufferedImage(64,32,BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<32;y++)for(int x=0;x<64;x++)texture.setRGB(x,y,0xffa7b0b4);
        for(int y=0;y<16;y++)for(int x=32;x<64;x++)texture.setRGB(x,y,0);
        texture.setRGB(10,11,0xff343d43);texture.setRGB(13,11,0xff343d43);
        return texture;
    }
}
