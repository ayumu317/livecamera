import {writeFileSync} from "node:fs";
import {addLandmarkWorks} from "../../livecamera-sites/lib/landmark-works.ts";
const rows=[];
for(const [area,place,query] of [
 ["东京","神田明神","東京 神田明神"],["东京","东京 Big Sight","東京ビッグサイト"],
 ["东京","东京彩虹大桥","東京 レインボーブリッジ"],["镰仓","镰仓高校前平交道","鎌倉高校前 1号踏切"],
 ["滋贺","丰乡小学旧校舍","豊郷小学校旧校舎群"],["京都","出町桝形商店街","京都 出町桝形商店街"]
]){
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
