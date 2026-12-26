package com.nearli.app;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Formats common opening_hours rules and preserves complex rules as supplied. */
final class HoursDisplay {
    private static final String[] SHORT={"Mo","Tu","We","Th","Fr","Sa","Su"};
    private static final Pattern RULE=Pattern.compile(
        "^(Mo|Tu|We|Th|Fr|Sa|Su)(?:-(Mo|Tu|We|Th|Fr|Sa|Su))?\\s+(off|closed|\\d{2}:\\d{2}-\\d{2}:\\d{2})$");
    private static String day(String shortName){
        for(int i=0;i<SHORT.length;i++)if(SHORT[i].equals(shortName))return Words.t(Place.DAYS[i]);
        return shortName;
    }
    static String format(String raw){
        if(raw==null||raw.isEmpty())return Words.t("Hours not listed");
        if(raw.trim().equals("24/7"))return Words.t("24 hours");
        StringBuilder out=new StringBuilder();
        for(String part:raw.split(";")){
            Matcher m=RULE.matcher(part.trim());
            if(!m.matches())return raw;
            if(out.length()>0)out.append('\n');
            out.append(day(m.group(1)));
            if(m.group(2)!=null)out.append(" – ").append(day(m.group(2)));
            String hours=m.group(3);
            out.append("  ·  ");
            if(hours.equals("off")||hours.equals("closed"))out.append(Words.t("Closed"));
            else out.append(hours.replace("-"," – "));
        }
        return out.toString();
    }
}
