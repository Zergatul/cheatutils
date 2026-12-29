package com.zergatul.cheatutils.clienttest;

import com.google.gson.Gson;
import com.zergatul.cheatutils.features.web.ScriptsDocsWebApi;
import com.zergatul.cheatutils.scripting.ScriptType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ScriptsDocsTests {

    @BeforeAll
    public static void init() {
        ClientTestEnvironment.minecraft();
    }

    @Test
    public void listsMethodsAtAllLevelsOnce() {
        List<String> refs = getRefs(ScriptType.EVENTS);
        assertEquals(1, count(refs, "events", "onTickEnd"));
        assertEquals(1, count(refs, "events.modules.killAura", "addTargetFilter"));
        assertEquals(1, count(refs, "events.modules.aimAssist", "addTargetFilter"));
    }

    @Test
    public void skipsMethodsNotAvailableForScriptType() {
        List<String> refs = getRefs(ScriptType.KEYBINDING);
        assertEquals(0, count(refs, "events.modules.killAura", "addTargetFilter"));
    }

    private static List<String> getRefs(ScriptType type) {
        return Arrays.asList(new Gson().fromJson(ScriptsDocsWebApi.INSTANCE.get(type.name()), String[].class));
    }

    private static long count(List<String> refs, String prefix, String method) {
        return refs.stream().filter(ref -> ref.startsWith(prefix + ".<span class=\"method\">" + method + "</span>(")).count();
    }
}
