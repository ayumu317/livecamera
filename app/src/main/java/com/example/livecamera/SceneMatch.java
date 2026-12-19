package com.example.livecamera;

import android.content.Context;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Read only on a point-matching worker. A season or event by itself never selects a frame. */
final class SceneMatch {
    private static volatile WorkPlace[] catalog;
    private final String location;
    private final WorkPlace entry;

    static SceneMatch forWork(Context context,String subject,String location) {
        WorkPlace[] rows=catalog;
        if(rows==null){
            try(Reader reader=new InputStreamReader(context.getAssets().open("work_places.json"),StandardCharsets.UTF_8)){
                rows=new Gson().fromJson(reader,WorkPlace[].class);
                catalog=rows;
            }catch(IOException | JsonParseException error){rows=new WorkPlace[0];}
        }
        return new SceneMatch(rows,subject,location);
    }

    SceneMatch(WorkPlace[] rows,String subject,String location){
        this.location=location;
        WorkPlace found=null;
        for(WorkPlace row:rows){
            if(!String.valueOf(row.id).equals(subject))continue;
            if(matches(row,location)){
                if(found!=null){found=null;break;}
                found=row;
            }
        }
        entry=found;
    }

    private static boolean matches(WorkPlace row,String name){
        if(name==null || name.isEmpty())return false;
        String key=SceneReference.landmarkKey(name);
        for(String alias:new String[]{row.place,row.query}){
            String aliasKey=SceneReference.landmarkKey(alias);
            if(aliasKey.length()<3)continue;
            if(key.equals(aliasKey))return true;
            if(key.endsWith(aliasKey) && key.substring(0,key.length()-aliasKey.length())
                    .matches("(日本)?(东京|東京|東京都|大阪|大阪市|京都|京都府|宇治市|千代田区|沼津市|新宿区|世田谷区)?"))return true;
        }
        return SceneReference.matchesLandmark(name,row.place,row.query);
    }

    int score(String name,String cn,String mark,String episode){
        return score("",name,cn,mark,episode);
    }

    int score(String id,String name,String cn,String mark,String episode){
        // Detail and lite endpoints may omit mark. Only use known IDs inside
        // the matching subject and venue. Do not infer an episode from an ID.
        if(entry!=null && entry.id==296659){
            if("东京 Big Sight".equals(entry.place)){
                if("4s6dzr6ml".equals(id))return 0; // station platform
                if("4s6dzr90z".equals(id) || "4s6dzr8hh".equals(id))return 1;
            }
            if("东京台场购物广场".equals(entry.place) && "4s6dzr7gg".equals(id))return 1;
        }
        if(entry!=null && ("live".equals(entry.kind)||"collaboration".equals(entry.kind)))return 0;
        boolean same=SceneReference.matchesPoint(location,name,cn,mark);
        if(!same && entry!=null && entry.id==328609 && "下北泽站".equals(entry.place)){
            same="下北沢駅前".equals(name) || "下北沢駅東口".equals(name);
        }
        if(!same && (entry==null || (!matches(entry,name) && !matches(entry,cn))))return 0;
        if(entry==null || entry.episode<=0 || episode==null)return 1;
        return episode.trim().matches("(?:第|[Ee][Pp]\\.?)?\\s*0*"+entry.episode+"(?:\\.0+)?\\s*[集話话]?")?2:1;
    }
}
