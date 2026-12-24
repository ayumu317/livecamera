package com.example.livecamera;

import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class ResearchEvidenceTest {
    private AnimeCandidateGroups.Work evidence(String relation, int episode, String status, String domain) {
        return new AnimeCandidateGroups.Work("Winter","",Collections.emptyList(),54,relation,episode,"",
                status, Collections.singletonList("https://"+domain+"/"));
    }

    @Test public void lateEvidencePreservesSourcesWithoutInflatingConfidence() {
        AnimeCandidateGroups.Work scene=evidence("scene",2,"page_checked","first.org");
        List<AnimeCandidateGroups.Work> list=Collections.singletonList(scene);
        for (String relation : new String[]{"live","collaboration","web_search","scene"}) {
            AnimeCandidateGroups.Work other=evidence(relation,relation.equals("scene")?3:0,"cross_checked","other.org");
            AnimeCandidateGroups.Work result=AnimeCandidateGroups.mergeResearch(list,Collections.singletonList(other),"").get(0);
            assertEquals(2,result.landmarkEpisode);
            assertEquals(scene.sources,result.sources);
            assertEquals("page_checked",result.researchStatus);
        }
        for(int i=0;i<6;i++) list=AnimeCandidateGroups.mergeResearch(list,
                Collections.singletonList(evidence("scene",2,"snippet","source"+i+".org")),"");
        assertEquals(4,list.get(0).sources.size());
        assertEquals("page_checked",list.get(0).researchStatus);
        assertEquals(scene.sources.get(0),list.get(0).sources.get(0));
    }

    @Test public void lateSnippetDoesNotReplaceOfficialEvent() {
        AnimeCandidateGroups.Work event=evidence("live",0,"","venue.org");
        AnimeCandidateGroups.Work result=AnimeCandidateGroups.mergeResearch(Collections.singletonList(event),
                Collections.singletonList(evidence("web_search",0,"snippet","other.org")),"").get(0);
        assertEquals("live",result.landmarkRelation);
        assertEquals(event.sources,result.sources);
    }
}
