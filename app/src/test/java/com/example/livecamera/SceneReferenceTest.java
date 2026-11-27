package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SceneReferenceTest {
    @Test
    public void distinguishesSameLandmarkNamesFromNearbyOdaibaSpots() {
        assertTrue(SceneReference.matchesLandmark("东京台场彩虹大桥", "レインボーブリッジ 南側"));
        assertTrue(SceneReference.matchesLandmark("东京国际展示场", "東京ビッグサイト"));
        assertTrue(SceneReference.matchesLandmark("东京 Big Sight", "東京ビッグサイト"));
        assertTrue(SceneReference.matchesLandmark("大阪城音樂廳", "OSAKA-JO HALL"));
        assertFalse(SceneReference.matchesLandmark("东京台场彩虹大桥", "お台場海浜公園", "DiverCity"));
        assertFalse(SceneReference.matchesLandmark("大阪城音乐厅", "大阪城天守阁"));
        assertFalse(SceneReference.matchesLandmark("台场", "台場"));
    }

    @Test
    public void acceptsPointsAndUserAnitabiFramesWhileRejectingWorkCover() {
        AnitabiApiClient.BangumiLiteResponse work = new AnitabiApiClient.BangumiLiteResponse();
        work.setId("296659");
        work.setCover("https://image.anitabi.cn/bangumi/296659.jpg?plan=h160");

        AnitabiApiClient.PointDetail pointsFrame = new AnitabiApiClient.PointDetail();
        pointsFrame.setId("4s6dzr90z");
        pointsFrame.setName("2F 会議棟下");
        pointsFrame.setEp("第09話「仲間でライバル」");
        pointsFrame.setMark("江東区有明,有明南地区 D区画,東京ビッグサイト");
        pointsFrame.setImage("https://image.anitabi.cn/points/296659/4s6dzr90z.jpg?plan=h160");
        assertTrue(SceneReference.matchesPoint("东京 Big Sight", pointsFrame.getName(), pointsFrame.getCn(), pointsFrame.getMark()));
        assertFalse(SceneReference.matchesPoint("东京 Big Sight", "其他展馆", null, "可看到東京ビッグサイト"));
        SceneReference ref1 = SceneReference.forPoint(pointsFrame, work, true);
        assertNotNull(ref1);
        assertEquals("https://image.anitabi.cn/points/296659/4s6dzr90z.jpg?plan=h360", ref1.imageUrl);
        assertEquals("https://www.anitabi.cn/map?bangumiId=296659", ref1.sourceUrl);
        assertEquals("第09話「仲間でライバル」", ref1.episode);
        assertEquals("江東区有明,有明南地区 D区画,東京ビッグサイト", ref1.note);
        assertTrue(ref1.pointFrame);

        AnitabiApiClient.PointDetail userFrame = new AnitabiApiClient.PointDetail();
        userFrame.setId("ops98elm8");
        userFrame.setName("東雲公園");
        userFrame.setImage("https://image.anitabi.cn/user/0/bangumi/296659/points/ops98elm8-1727870514736.jpg?plan=h160");
        SceneReference ref2 = SceneReference.forPoint(userFrame, work, false);
        assertNotNull(ref2);
        assertEquals("https://image.anitabi.cn/user/0/bangumi/296659/points/ops98elm8-1727870514736.jpg?plan=h360", ref2.imageUrl);
        assertEquals("https://www.anitabi.cn/map?bangumiId=296659", ref2.sourceUrl);
        assertTrue(ref2.pointFrame);

        AnitabiApiClient.PointDetail workCoverAsPoint = new AnitabiApiClient.PointDetail();
        workCoverAsPoint.setId("p3");
        workCoverAsPoint.setName("错误封面");
        workCoverAsPoint.setImage("https://image.anitabi.cn/bangumi/296659.jpg?plan=h160");
        assertNull(SceneReference.forPoint(workCoverAsPoint, work, false));
    }
}
