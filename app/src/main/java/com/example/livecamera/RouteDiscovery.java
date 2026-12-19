package com.example.livecamera;

import com.google.gson.*;
import java.util.*;

/** Coordinates are transient Google results. Never serialize them into the work catalog. */
final class RouteDiscovery {
    static final class Pin {
        final JsonObject location;
        final List<WorkPlace> works;
        final double x,y,meters;
        Pin(JsonObject location,List<WorkPlace> works,List<List<double[]>> lines) {
            this.location=location;
            this.works=works;
            double lat=Math.toRadians(location.get("latitude").getAsDouble());
            x=.5+location.get("longitude").getAsDouble()/360;
            y=.5-Math.log(Math.tan(Math.PI/4+lat/2))/(2*Math.PI);
            meters=distance(x,y,lines)*40075017*Math.cos(lat);
        }
    }

    static double distance(double x,double y,List<List<double[]>> lines) {
        double min=Double.POSITIVE_INFINITY;
        for(List<double[]> line:lines) for(int i=1;i<line.size();i++){
            double[] a=line.get(i-1),b=line.get(i);
            double dx=b[0]-a[0],dy=b[1]-a[1],len=dx*dx+dy*dy;
            double t=len==0?0:Math.max(0,Math.min(1,((x-a[0])*dx+(y-a[1])*dy)/len));
            min=Math.min(min,Math.hypot(x-a[0]-dx*t,y-a[1]-dy*t));
        }
        return min;
    }

    static final class Option {
        final int slot;
        final JsonObject response;
        final JsonObject trip;
        int seconds,meters,wait,closing;
        boolean measured=true;
        Option(int slot,JsonObject response) {
            this.slot=slot;
            this.response=response;
            trip=response.getAsJsonObject("current");
            for(JsonElement element:trip.getAsJsonArray("items")){
                JsonObject item=element.getAsJsonObject();
                add(item.getAsJsonObject("leg"));
                wait+=item.get("wait_minutes").getAsInt();
                if("closing_soon".equals(item.get("risk").getAsString())) closing++;
            }
            if(trip.get("back") instanceof JsonObject) add(trip.getAsJsonObject("back"));
        }
        private void add(JsonObject leg){
            seconds+=leg.get("seconds").getAsInt();
            if(leg.get("meters") instanceof JsonPrimitive) meters+=leg.get("meters").getAsInt();
            else measured=false;
        }
        boolean betterThan(Option other){
            if(other==null) return true;
            if(closing!=other.closing) return closing<other.closing;
            int cost=seconds+wait*60, previous=other.seconds+other.wait*60;
            return cost==previous ? seconds<other.seconds : cost<previous;
        }
        String delta(Option base,int stay){
            int extra=seconds-base.seconds;
            return "步行变化 "+signed(extra/60.0)+" 分钟"+
                    (measured && base.measured?" · "+(meters>=base.meters?"+":"")+(meters-base.meters)+" 米":"")+
                    "\n停留 "+stay+" 分钟 · 等待变化 "+signed(wait-base.wait)+" 分钟"+
                    "\n总用时变化约 "+signed(extra/60.0+stay+wait-base.wait)+" 分钟";
        }
        private String signed(double value){return String.format(Locale.ROOT,"%+.1f",value);}
    }
}
