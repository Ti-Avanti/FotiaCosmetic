package gg.fotia.cosmetic.gui.preview;

import gg.fotia.futureui.api.RasterImage;
import java.util.*;
import static gg.fotia.cosmetic.gui.preview.ModelMesh.*;

/** 有深度缓冲的正交像素渲染，不抗锯齿、不读取主线程玩家对象。 */
public final class PixelModelRenderer {
    private PixelModelRenderer() {}
    private record Vertex(double x,double y,double z,double u,double v) {}
    public static RasterImage render(List<Face> faces,int width,int height,double yaw) {
        if(faces.isEmpty())return new RasterImage(width,height,new int[width*height]);
        Point origin=new Point(0,0,0),rotation=new Point(-10,yaw,0);
        List<Face> posed=faces.stream().map(f->f.transform(p->p.rotate(origin,rotation))).toList();
        double minX=Double.POSITIVE_INFINITY,maxX=-minX,minY=minX,maxY=-minX;
        for(Face face:posed)for(Point p:List.of(face.a(),face.b(),face.c(),face.d())) {minX=Math.min(minX,p.x());maxX=Math.max(maxX,p.x());minY=Math.min(minY,p.y());maxY=Math.max(maxY,p.y());}
        double scale=Math.min((width-12)/Math.max(1,maxX-minX),(height-12)/Math.max(1,maxY-minY));
        double cx=(minX+maxX)/2,cy=(minY+maxY)/2;
        int[] pixels=new int[width*height];double[] depth=new double[pixels.length];Arrays.fill(depth,Double.POSITIVE_INFINITY);
        for(Face face:posed) {
            List<Point> points=List.of(face.a(),face.b(),face.c(),face.d());
            double[][] uv={{face.u1(),face.v1()},{face.u2(),face.v1()},{face.u2(),face.v2()},{face.u1(),face.v2()}};
            Vertex[] vertices=new Vertex[4];int turn=Math.floorMod(face.rotation()/90,4);
            for(int i=0;i<4;i++){Point p=points.get(i);double[] t=uv[(i+turn)%4];vertices[i]=new Vertex(width/2.0+(p.x()-cx)*scale,height/2.0-(p.y()-cy)*scale,p.z(),t[0],t[1]);}
            Point a=face.a(),b=face.b(),d=face.d();double ax=b.x()-a.x(),ay=b.y()-a.y(),az=b.z()-a.z(),bx=d.x()-a.x(),by=d.y()-a.y(),bz=d.z()-a.z();
            double nx=ay*bz-az*by,ny=az*bx-ax*bz,nz=ax*by-ay*bx,length=Math.sqrt(nx*nx+ny*ny+nz*nz);
            double light=length==0?1:.68+.32*Math.abs((nx*.3+ny*.7-nz*.65)/length);
            triangle(vertices[0],vertices[1],vertices[2],face,light,pixels,depth,width,height);
            triangle(vertices[0],vertices[2],vertices[3],face,light,pixels,depth,width,height);
        }
        return new RasterImage(width,height,pixels);
    }
    private static double edge(Vertex a,Vertex b,double x,double y){return (x-a.x)*(b.y-a.y)-(y-a.y)*(b.x-a.x);}
    private static void triangle(Vertex a,Vertex b,Vertex c,Face face,double light,int[] pixels,double[] depth,int width,int height) {
        double area=edge(a,b,c.x,c.y);if(Math.abs(area)<.00001)return;
        int left=Math.max(0,(int)Math.floor(Math.min(a.x,Math.min(b.x,c.x)))),right=Math.min(width-1,(int)Math.ceil(Math.max(a.x,Math.max(b.x,c.x))));
        int top=Math.max(0,(int)Math.floor(Math.min(a.y,Math.min(b.y,c.y)))),bottom=Math.min(height-1,(int)Math.ceil(Math.max(a.y,Math.max(b.y,c.y))));
        for(int y=top;y<=bottom;y++)for(int x=left;x<=right;x++) {
            double u=edge(b,c,x+.5,y+.5)/area,v=edge(c,a,x+.5,y+.5)/area,w=1-u-v;if(u<-.0001||v<-.0001||w<-.0001)continue;
            double z=u*a.z+v*b.z+w*c.z;int index=y*width+x;if(z>=depth[index])continue;
            int tx=Math.clamp((int)Math.floor(u*a.u+v*b.u+w*c.u),0,face.texture().getWidth()-1);
            int ty=Math.clamp((int)Math.floor(u*a.v+v*b.v+w*c.v),0,face.texture().getHeight()-1);
            int color=face.texture().getRGB(tx,ty);if((color>>>24)<128)continue;
            int red=(int)(((color>>16)&255)*light),green=(int)(((color>>8)&255)*light),blue=(int)((color&255)*light);
            pixels[index]=0xff000000|(Math.min(255,red)&0xfc)<<16|(Math.min(255,green)&0xfc)<<8|(Math.min(255,blue)&0xfc);depth[index]=z;
        }
    }
}
