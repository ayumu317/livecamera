package com.example.livecamera;

import android.content.Context;
import android.graphics.*;
import android.util.Base64;
import android.view.*;
import android.widget.TextView;
import com.google.gson.*;
import java.io.IOException;
import java.util.*;
import java.util.function.BooleanSupplier;
import okhttp3.*;
import android.graphics.Path;

/** Web Mercator viewport. Only the visible Google grid lives in memory. */
final class WalkingMap extends View {
    private final OkHttpClient client;
    private final SitesApiSupport api;
    private final TextView credit;
    private final BooleanSupplier valid;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final List<List<double[]>> lines=new ArrayList<>();
    private final float density;
    private final int offset,count;
    private final ScaleGestureDetector pinch;
    private final GestureDetector drag;
    private double left=1,right=0,top=1,bottom=0,cx,cy,zoom;
    private int tileX,tileY,tileZ,columns;
    private Bitmap[] tiles;
    private int serial;
    private Call active;
    private final Runnable refresh=this::fetchGrid;
    private boolean moving;

    WalkingMap(Context context, OkHttpClient client,SitesApiSupport api,TextView credit,
               JsonObject route, BooleanSupplier valid){
        super(context);
        this.client=client;this.api=api;this.credit=credit;this.valid=valid;
        density=getResources().getDisplayMetrics().density;
        offset=Math.max(0,route.get("selected").getAsInt());count=route.get("count").getAsInt();
        setContentDescription("Google Maps 步行路线图");
        setBackgroundColor(0xffe7ebee);
        for(JsonElement e:route.getAsJsonArray("legs")){
            List<double[]> line=decode(e.getAsJsonObject().getAsJsonObject("polyline").get("encodedPolyline").getAsString());
            for(double[] point:line){
                left=Math.min(left,point[0]);right=Math.max(right,point[0]);
                top=Math.min(top,point[1]);bottom=Math.max(bottom,point[1]);
            }
            lines.add(line);
        }
        if(lines.isEmpty())throw new IllegalArgumentException();
        pinch=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector g){
                scale(g.getFocusX(),g.getFocusY(),g.getScaleFactor());return true;
            }
        });
        drag=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){return true;}
            @Override public boolean onScroll(MotionEvent a,MotionEvent b,float x,float y){
                if(!pinch.isInProgress()&&b.getPointerCount()==1){
                    cx+=x/world();cy+=y/world();changed();
                }
                return true;
            }
            @Override public boolean onSingleTapConfirmed(MotionEvent e){
                for(int i=pins.size()-1;i>=0;i--){
                    RouteDiscovery.Pin p=pins.get(i);
                    if(Math.hypot(px(p.x)-e.getX(),py(p.y)-18*density-e.getY())<22*density){
                        if(isAttachedToWindow() && valid.getAsBoolean()) select.accept(i);
                        return true;
                    }
                }
                return false;
            }
            @Override public boolean onDoubleTap(MotionEvent e){scale(e.getX(),e.getY(),2);return true;}
        });
    }
    static List<double[]> decode(String encoded){
        List<double[]> points=new ArrayList<>();
        int i=0,lat=0,lon=0;
        while(i<encoded.length()){
            for(int axis=0;axis<2;axis++){
                int bits=0,shift=0,c;
                do {
                    if(i>=encoded.length()||shift>30)throw new IllegalArgumentException();
                    c=encoded.charAt(i++)-63;
                    if(c<0||c>63)throw new IllegalArgumentException();
                    bits|=(c&31)<<shift;shift+=5;
                }while(c>=32);
                int delta=(bits>>>1)^-(bits&1);
                if(axis==0)lat+=delta;else lon+=delta;
            }
            if(Math.abs((long)lat)>8505113||Math.abs((long)lon)>18000000)throw new IllegalArgumentException();
            double sin=Math.sin(Math.toRadians(lat/1e5));
            points.add(new double[]{.5+lon/36e6,.5-Math.log((1+sin)/(1-sin))/(4*Math.PI)});
        }
        if(points.size()<2)throw new IllegalArgumentException();
        return points;
    }
    double zoomLevel(){return zoom;}
    double centerX(){return cx;}
    private double base(){return Math.max(256*density,Math.max(getWidth(),getHeight())/2.0);}
    private double world(){return base()*Math.pow(2,zoom);}
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){if(w>0&&h>0)fit();}
    private List<RouteDiscovery.Pin> pins=new ArrayList<>();
    private java.util.function.IntConsumer select;
    void layer(List<RouteDiscovery.Pin> points,java.util.function.IntConsumer onSelect){
        pins=new ArrayList<>(points);
        select=onSelect;
        for(RouteDiscovery.Pin p:pins){
            left=Math.min(left,p.x);right=Math.max(right,p.x);
            top=Math.min(top,p.y);bottom=Math.max(bottom,p.y);
        }
    }
    void fit(){
        cx=(left+right)/2;cy=(top+bottom)/2;
        zoom=Math.log(.74*Math.min(getWidth()/Math.max(right-left,1e-8),getHeight()/Math.max(bottom-top,1e-8))/base())/Math.log(2);
        zoom=Math.max(3,Math.min(18,zoom));changed();
    }
    void zoomBy(double factor){scale(getWidth()/2f,getHeight()/2f,factor);}
    private void scale(float x,float y,double factor){
        double before=world();
        zoom=Math.min(19,Math.max(3,zoom+Math.log(factor)/Math.log(2)));
        cx+=(x-getWidth()/2.0)*(1/before-1/world());
        cy+=(y-getHeight()/2.0)*(1/before-1/world());changed();
    }
    private void changed(){
        double w=getWidth()/2.0/world(),h=getHeight()/2.0/world();
        cx=Math.max(w,Math.min(1-w,cx));cy=Math.max(h,Math.min(1-h,cy));
        invalidate();serial++;removeCallbacks(refresh);
        if(!moving)postDelayed(refresh,180);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){moving=true;getParent().requestDisallowInterceptTouchEvent(true);}
        pinch.onTouchEvent(e);drag.onTouchEvent(e);
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
            moving=false;getParent().requestDisallowInterceptTouchEvent(false);changed();
        }
        return true;
    }
    @Override protected void onDetachedFromWindow(){
        serial++;removeCallbacks(refresh);if(active!=null)active.cancel();tiles=null;super.onDetachedFromWindow();
    }
    private void fetchGrid(){
        if(!valid.getAsBoolean()||!isAttachedToWindow())return;
        int z=(int)Math.floor(zoom),n=1<<z;
        double dx=getWidth()*.5/world(),dy=getHeight()*.5/world();
        int x=Math.max(0,(int)((cx-dx)*n)),y=Math.max(0,(int)((cy-dy)*n));
        int w=Math.min(n,(int)Math.ceil((cx+dx)*n))-x,h=Math.min(n,(int)Math.ceil((cy+dy)*n))-y;
        if(active!=null)active.cancel();
        if(tiles!=null&&z==tileZ&&x>=tileX&&y>=tileY&&x+w<=tileX+columns&&y+h<=tileY+tiles.length/columns)return;
        int ticket=++serial;
        credit.setText(tiles==null?"Google Maps · 加载中…":credit.getText());
        JsonObject q=new JsonObject();
        q.addProperty("x",x);q.addProperty("y",y);q.addProperty("w",w);q.addProperty("h",h);q.addProperty("z",z);
        Request request=api.newRequestBuilder(api.newUrlBuilder("api/app/agent/routes/viewport").build())
                .post(RequestBody.create(q.toString(),MediaType.get("application/json"))).build();
        active=client.newCall(request);
        active.enqueue(new Callback(){
            private void failed(){post(()->{
                if(ticket==serial&&valid.getAsBoolean()){
                    tiles=null;credit.setText("Google Maps · 底图不可用，点复位重试");invalidate();
                }
            });}
            public void onFailure(Call call,IOException error){failed();}
            public void onResponse(Call call,Response response){
                try(Response r=response){
                    if(!r.isSuccessful()){failed();return;}
                    JsonObject data=SitesApiSupport.unwrapDataElement(r.body().string()).getAsJsonObject();
                    String source=data.get("copyright").getAsString();
                    Bitmap[] images=new Bitmap[w*h];
                    for(int i=0;i<images.length;i++){
                        byte[] bytes=Base64.decode(data.getAsJsonArray("tiles").get(i).getAsString(),Base64.DEFAULT);
                        images[i]=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
                        if(images[i]==null){failed();return;}
                    }
                    post(()->{
                        if(ticket!=serial||!valid.getAsBoolean())return;
                        tiles=images;columns=w;tileX=x;tileY=y;tileZ=z;
                        credit.setText("Google Maps  "+source);invalidate();
                    });
                }catch(Exception e){failed();}
            }
        });
    }
    private float px(double x){return (float)(getWidth()/2.0+(x-cx)*world());}
    private float py(double y){return (float)(getHeight()/2.0+(y-cy)*world());}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        if(tiles==null)return;
        double n=1<<tileZ;
        for(int i=0;i<tiles.length;i++){
            int x=tileX+i%columns,y=tileY+i/columns;
            c.drawBitmap(tiles[i],null,new RectF(px(x/n),py(y/n),px((x+1)/n)+1,py((y+1)/n)+1),paint);
        }
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
        for(int i=0;i<lines.size();i++){
            Path p=new Path();
            boolean first=true;
            for(double[] pt:lines.get(i)){
                if(first)p.moveTo(px(pt[0]),py(pt[1]));else p.lineTo(px(pt[0]),py(pt[1]));
                first=false;
            }
            paint.setStrokeWidth(density*6);paint.setColor(Color.WHITE);c.drawPath(p,paint);
            paint.setStrokeWidth(density*4);paint.setColor(offset+i>=count?0xffca3e69:0xff4059e8);c.drawPath(p,paint);
        }
        paint.setStyle(Paint.Style.FILL);paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(13*density);
        for(int i=lines.size();i>=0;i--){
            List<double[]> l=lines.get(Math.max(0,i-1));
            double[] p=l.get(i==0?0:l.size()-1);
            int num=i+offset;
            float x=px(p[0]),y=py(p[1]);
            paint.setColor(Color.WHITE);c.drawCircle(x,y,13*density,paint);
            paint.setColor(num==0||num>count?0xff007659:0xff3647c5);c.drawCircle(x,y,11*density,paint);
            paint.setColor(Color.WHITE);c.drawText(num==0||num>count?"S":String.valueOf(num),x,y+4*density,paint);
        }
        for(int i=0;i<pins.size();i++){
            RouteDiscovery.Pin p=pins.get(i);
            float x=px(p.x),y=py(p.y);
            paint.setColor(0xffa21b61);paint.setStrokeWidth(3*density);
            c.drawLine(x,y,x,y-18*density,paint);
            paint.setColor(Color.WHITE);c.drawCircle(x,y-18*density,14*density,paint);
            paint.setColor(0xffa21b61);c.drawCircle(x,y-18*density,12*density,paint);
            paint.setColor(Color.WHITE);c.drawText(String.valueOf((char)('A'+i)),x,y-14*density,paint);
        }
    }
}
