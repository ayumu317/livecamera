package com.example.livecamera;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Result-scoped identities. Aliases aid lookup, but never merge different full titles. */
final class AnimeCandidateGroups {
    private static final Pattern EXAMPLE_TITLE = Pattern.compile(
            "候[选選]作品[零〇一二三四五六七八九十百0-9]*(?:的)?完整名[称稱]");
    private static final Pattern EXAMPLE_DECORATION = Pattern.compile("[\\s《》「」『』]");

    static final class Work {
        final String nameCn;
        final String nameJa;
        final List<String> aliases;
        final int bangumiSubjectId;
        final String landmarkRelation;
        final int landmarkEpisode;
        final String landmarkScene;
        final String researchStatus;
        final List<String> sources;

        Work(String nameCn, String nameJa, List<String> aliases) {
            this(nameCn, nameJa, aliases, 0, "", 0, "");
        }

        Work(String nameCn, String nameJa, List<String> aliases, int bangumiSubjectId,
             String landmarkRelation, int landmarkEpisode, String landmarkScene) {
            this(nameCn, nameJa, aliases, bangumiSubjectId, landmarkRelation, landmarkEpisode,
                    landmarkScene, "", Collections.emptyList());
        }

        Work(String nameCn, String nameJa, List<String> aliases, int bangumiSubjectId,
             String landmarkRelation, int landmarkEpisode, String landmarkScene,
             String researchStatus, List<String> sources) {
            this.researchStatus = researchStatus;
            this.sources = Collections.unmodifiableList(new ArrayList<>(sources));
            this.nameCn = candidateTitle(nameCn);
            this.nameJa = candidateTitle(nameJa);
            this.aliases = Collections.unmodifiableList(unique(aliases));
            this.bangumiSubjectId = bangumiSubjectId;
            this.landmarkRelation = landmarkRelation;
            this.landmarkEpisode = landmarkEpisode;
            this.landmarkScene = landmarkScene;
        }

        String preferredName() { return nameCn.isEmpty() ? nameJa : nameCn; }
        boolean hasLandmarkSceneEvidence() {
            return bangumiSubjectId > 0 && landmarkRelation.equals("scene");
        }

        String landmarkEvidenceLabel() {
            if (bangumiSubjectId <= 0) return "";
            String note = researchNote();
            String relation = relationLabel();
            return note.isEmpty() ? relation : relation.isEmpty() ? note : relation + " · " + note;
        }

        String researchNote() {
            switch (researchStatus) {
                case "cross_checked": return "多来源支持地点关联";
                case "point_match": return "同一作品有同名点位";
                case "page_checked": return "已核对网页正文";
                case "snippet": return "搜索摘要 · 正文待核实";
                default: return "";
            }
        }

        String relationLabel() {
            switch (landmarkRelation) {
                case "scene":
                    String label = landmarkEpisode > 0 ? "取景 · 第 " + landmarkEpisode + " 集" : "有取景资料";
                    return landmarkScene.isEmpty() ? label : label + " · " + landmarkScene;
                case "pilgrimage": return "官方巡礼关联 · 分镜待核实";
                case "live": return landmarkScene.isEmpty() ? "官方演出" : "官方演出 · " + landmarkScene;
                case "collaboration": return "官方联名或展览";
                case "web_search": return researchStatus.isEmpty() ? "联网找到的地标线索 · 待核实" : "地标线索";
                default: return "地标关联 · Bangumi 已校验";
            }
        }

        List<String> displayNames() {
            List<String> names = new ArrayList<>();
            add(names, nameCn);
            add(names, nameJa);
            return names;
        }
        List<String> searchNames() {
            List<String> names = displayNames();
            for (String alias : aliases) add(names, alias);
            return names;
        }
        boolean matches(String name) { return contains(searchNames(), name); }
    }

    private AnimeCandidateGroups() { }

    static List<Work> parse(JsonObject result) {
        List<Work> groups = new ArrayList<>();
        JsonElement value = result.get("anime_candidates");
        if (value != null && value.isJsonArray()) {
            int count = 0;
            for (JsonElement item : value.getAsJsonArray()) {
                if (++count > 40) break;
                if (!item.isJsonObject()) continue;
                JsonObject object = item.getAsJsonObject();
                Work work = new Work(text(object.get("name_cn")), text(object.get("name_ja")),
                        strings(object.get("aliases")), subjectId(object.get("bangumi_subject_id")),
                        text(object.get("landmark_relation")), subjectId(object.get("landmark_episode")),
                        text(object.get("landmark_scene")), text(object.get("research_status")),
                        ResearchLinks.sources(object));
                if (work.preferredName().isEmpty()) continue;
                int duplicate = -1;
                for (int i = 0; i < groups.size(); i++) if (sameWork(groups.get(i), work)) { duplicate = i; break; }
                if (duplicate < 0) groups.add(work);
                else {
                    Work old = groups.get(duplicate);
                    groups.set(duplicate, combine(old, work, true));
                }
            }
        }
        return withLegacyNames(groups, strings(result.get("anime_names")));
    }

    static List<Work> withLegacyNames(List<Work> metadata, List<String> names) {
        List<Work> groups = metadata == null ? new ArrayList<>() : new ArrayList<>(metadata);
        for (String name : unique(names)) {
            // A shared alias is not selectable by itself; retain the distinct full work cards.
            boolean represented = false;
            for (Work work : groups) if (work.matches(name)) { represented = true; break; }
            if (!represented) {
                Work legacy = legacy(name);
                for (Work work : groups) if (sameWork(work, legacy)) { represented = true; break; }
                if (!represented) groups.add(legacy);
            }
        }
        return groups;
    }

    static List<Work> mergeResearch(List<Work> current, List<Work> additions, String personal) {
        List<Work> merged = new ArrayList<>(current);
        for (Work hit : additions) {
            if (hit.bangumiSubjectId <= 0) continue;
            int index = -1;
            for (int i=0; i<merged.size(); i++) {
                if (sameWork(merged.get(i), hit)) { index=i; break; }
            }
            if (index < 0) {
                if (merged.size() < 40) merged.add(hit);
                continue;
            }
            Work old = merged.get(index);
            merged.set(index, combine(old, hit, old.preferredName().equals(personal)));
        }
        return merged;
    }

    private static int strength(Work work) {
        switch (work.researchStatus) {
            case "cross_checked": return 3;
            case "page_checked": case "point_match": return 2;
            case "snippet": return 1;
            default: return 0;
        }
    }

    private static int specificity(Work work) {
        if (work.landmarkRelation.isEmpty()) return 0;
        if (work.landmarkRelation.equals("web_search")) return 1;
        return work.hasLandmarkSceneEvidence() ? 3 : 2;
    }

    private static Work combine(Work old, Work hit, boolean keepName) {
        // Sources and verification apply only to their relation and episode.
        boolean compatible = old.landmarkRelation.equals(hit.landmarkRelation)
                && (old.landmarkEpisode == hit.landmarkEpisode || old.landmarkEpisode == 0 || hit.landmarkEpisode == 0);
        Work evidence = specificity(hit) > specificity(old) ? hit : old;
        if (compatible && old.landmarkEpisode == 0 && (hit.landmarkEpisode > 0
                || (old.landmarkScene.isEmpty() && !hit.landmarkScene.isEmpty()))) evidence = hit;
        Work verified = compatible ? (strength(hit) > strength(old) ? hit : old) : evidence;
        List<String> sources = new ArrayList<>(verified.sources);
        if (compatible) {
            for (String url : (verified == old ? hit : old).sources) {
                if (sources.size() >= 4) break;
                if (!sources.contains(url)) sources.add(url);
            }
        }
        List<String> names = old.searchNames();
        names.addAll(hit.searchNames());
        return new Work(old.nameCn.isEmpty() || (!keepName && !hit.nameCn.isEmpty()) ? hit.nameCn : old.nameCn,
                old.nameJa.isEmpty() || (!keepName && !hit.nameJa.isEmpty()) ? hit.nameJa : old.nameJa,
                names, Math.max(old.bangumiSubjectId, hit.bangumiSubjectId),
                evidence.landmarkRelation, evidence.landmarkEpisode, evidence.landmarkScene,
                verified.researchStatus, sources);
    }

    static List<String> preferredNames(List<Work> groups) {
        List<String> names = new ArrayList<>();
        for (Work work : groups) add(names, work.preferredName());
        return names;
    }

    static Work find(List<Work> groups, String name) {
        if (groups != null) {
            for (Work work : groups) if (contains(work.displayNames(), name)) return work;
            Work found = null;
            for (Work work : groups) if (work.matches(name)) {
                if (found != null) return legacy(name); // ambiguous short alias
                found = work;
            }
            if (found != null) return found;
        }
        return legacy(name);
    }

    static String selectionName(Work selected, String name, List<Work> groups) {
        // If two editions share the same translated title, submit the chosen
        // edition's distinct full JP title rather than an ambiguous CN label.
        for (Work other : groups) {
            if (other != selected && contains(other.displayNames(), name)) {
                for (String fullName : selected.displayNames()) {
                    boolean unique = true;
                    for (Work work : groups) if (work != selected && contains(work.displayNames(), fullName)) unique = false;
                    if (unique) return fullName;
                }
            }
        }
        return name;
    }

    static String key(String value) {
        // Do not strip punctuation: けいおん! and けいおん!! are different seasons.
        return Normalizer.normalize(clean(value), Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
    }

    private static Work legacy(String name) {
        List<String> known = AnimeCandidateAliases.displayNames(name);
        if (known.size() > 1) return new Work(known.get(0), known.get(1), Collections.singletonList(name));
        boolean japanese = clean(name).matches(".*[\\u3040-\\u30ff].*");
        return new Work(japanese ? "" : name, japanese ? name : "", Collections.emptyList());
    }

    private static boolean sameWork(Work a, Work b) {
        if (a.bangumiSubjectId > 0 && b.bangumiSubjectId > 0) return a.bangumiSubjectId == b.bangumiSubjectId;
        if (!a.nameCn.isEmpty() && !b.nameCn.isEmpty() && !key(a.nameCn).equals(key(b.nameCn))) return false;
        if (!a.nameJa.isEmpty() && !b.nameJa.isEmpty() && !key(a.nameJa).equals(key(b.nameJa))) return false;
        for (String name : a.displayNames()) if (contains(b.displayNames(), name)) return true;
        return false;
    }

    private static String clean(String value) {
        String text = value == null ? "" : value.trim();
        return text.substring(0, Math.min(300, text.length()));
    }

    private static String candidateTitle(String value) {
        String title = clean(value);
        String comparable = EXAMPLE_DECORATION.matcher(Normalizer.normalize(title, Normalizer.Form.NFKC)).replaceAll("");
        if (EXAMPLE_TITLE.matcher(comparable).matches()
                || comparable.equals("该作品完整中文名,未知则空字符串")
                || comparable.equals("该作品完整日文名,未知则空字符串")
                || comparable.equals("同一具体作品的简称、英文名、其他已知译名")) {
            return "";
        }
        return title;
    }
    private static String text(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? clean(value.getAsString()) : "";
    }

    private static int subjectId(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return 0;
        try {
            return Math.max(0, Integer.parseInt(value.getAsString()));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }
    private static List<String> strings(JsonElement value) {
        List<String> names = new ArrayList<>();
        if (value != null && value.isJsonArray()) {
            int count = 0;
            for (JsonElement item : value.getAsJsonArray()) {
                if (++count > 40) break;
                add(names, text(item));
            }
        }
        return names;
    }
    private static List<String> unique(List<String> values) {
        List<String> result = new ArrayList<>();
        if (values != null) for (String value : values) add(result, value);
        return result;
    }
    private static boolean contains(List<String> names, String name) {
        for (String value : names) if (key(value).equals(key(name))) return true;
        return false;
    }
    private static void add(List<String> names, String name) {
        String value = candidateTitle(name);
        if (!value.isEmpty() && !contains(names, value)) names.add(value);
    }
}
