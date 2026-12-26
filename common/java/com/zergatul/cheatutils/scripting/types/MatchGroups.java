package com.zergatul.cheatutils.scripting.types;

import com.zergatul.scripting.Getter;
import com.zergatul.scripting.IndexGetter;
import com.zergatul.scripting.PropertyDescription;
import com.zergatul.scripting.type.CustomType;

import java.util.Map;
import java.util.regex.MatchResult;

@CustomType(name = "MatchGroups")
public class MatchGroups {

    private final MatchResult result;
    private final Map<String, Integer> namedGroups;

    public MatchGroups(MatchResult result, Map<String, Integer> namedGroups) {
        this.result = result;
        this.namedGroups = namedGroups;
    }

    @PropertyDescription("Number of capture groups, excluding group 0.")
    @Getter(name = "count")
    public int getCount() {
        return result.groupCount();
    }

    @IndexGetter
    public MatchGroup getGroup(int index) {
        if (index < 0 || index > result.groupCount()) {
            return new MatchGroup(result, Integer.MIN_VALUE);
        } else {
            return new MatchGroup(result, index);
        }
    }

    @IndexGetter
    public MatchGroup getGroup(String name) {
        Integer index = namedGroups.get(name);
        if (index == null || index < 0 || index > result.groupCount()) {
            return new MatchGroup(result, Integer.MIN_VALUE);
        } else {
            return new MatchGroup(result, index);
        }
    }
}