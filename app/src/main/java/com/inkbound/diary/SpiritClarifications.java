package com.inkbound.diary;

import android.content.SharedPreferences;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Local spirit replies: available even when the connection or handwriting model is unavailable. */
final class SpiritClarifications {
    static final List<String> MESSAGES=Collections.unmodifiableList(Arrays.asList(
        "墨迹像一缕雾，从我眼前掠过。\n能再写一遍，让我看清些吗？",
        "这行字里藏着一道小谜题，\n我还没解开。能换个写法告诉我吗？",
        "我听见了笔尖的低语，\n却没辨清你的意思。再写一次，好吗？",
        "有几个字躲进了纸页的阴影。\n能再写一遍，让我把它们找回来吗？",
        "墨水已落下，我却还没读懂。\n你愿意换个写法，再告诉我一次吗？",
        "方才的字像星光一样交错，\n我没看明白。能再写给我一次吗？"
    ));
    private static final Random RANDOM=new Random();
    static String next(SharedPreferences prefs){
        int previous=prefs.getInt("lastClarification",-1),count=MESSAGES.size();
        int next=previous>=0&&previous<count?(previous+1+RANDOM.nextInt(count-1))%count:RANDOM.nextInt(count);
        // Persist the last choice so reopening the book does not immediately repeat the same reply.
        prefs.edit().putInt("lastClarification",next).apply();
        return MESSAGES.get(next);
    }
    private SpiritClarifications(){}
}
