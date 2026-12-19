import {writeFileSync} from "node:fs";
import {addLandmarkWorks} from "../../livecamera-sites/lib/landmark-works.ts";
import {catalog} from "../../livecamera-sites/lib/work-layer.ts";
const rows=[];
for(const [area,place,query] of catalog){
 const works=addLandmarkWorks({location_name:place,is_domestic:false,anime_candidates:[]},"anime").anime_candidates;
 if(!works.length) throw Error(place);
 for(const w of works){
   const {bangumi_subject_id:id,name_cn,name_ja,aliases,landmark_source_url:url,landmark_relation:kind,landmark_episode:episode,landmark_scene:scene}=w;
   if(!(id>0)||new URL(url).protocol!=="https:"||rows.some(r=>r.place===place&&r.id===id)) throw Error(place);
   rows.push({area,place,query,id,title:name_cn||name_ja,keywords:[name_ja,...aliases||[]].join("|"),url,kind,episode,scene});
 }
}
console.log(rows.length);
writeFileSync(new URL("../app/src/main/assets/work_places.json",import.meta.url),JSON.stringify(rows,null,2)+"\n");
