package com.inkbound.diary;

import android.content.SharedPreferences;

/** Stable inspiration per page. Actual progress comes exclusively from its persisted conversation. */
final class AdventureGuide {
    private static final String[] IDS={"owl-letter","moon-greenhouse","portrait-corridor","clock-tower"};
    private static final String[] CARDS={
        "会飞的半封信：星灯学院猫头鹰棚屋丢了一封信的下半页。可先观察信封或跟随羽毛，孩子也可另想办法。知识任务可用十以内配对、按文字线索排列送信顺序。每完成一步揭示一个收信人的线索，最后帮助把信送到一位紧张的新生手中。分支可去图书馆查落款或去棚屋找送信的猫头鹰。不是失踪儿童或危险追踪。",
        "月光温室：星灯学院温室里的一株银叶草把叶子藏起来了。可观察叶片、了解光照和盆土，不把缺水预设为唯一原因。知识任务可用植物需要适当水分、光照等常识，或数清花盆标签；提问前在情节中给足条件。帮助后发现叶子背面的一张星图，分支去图书馆辨认图案或跟园丁寻找另一株植物。所有操作仅发生在故事中，不要求现实采摘或尝试植物。",
        "画像走廊：星灯学院一幅画像里的骑士丢了回家的路线。可交谈、看路标或画出自己的办法。知识任务可用左右方向、先后顺序、简单字词谜语；避免歧义谜底。找对路后画像让出通道，发现会收集笑话的小画室；可以帮骑士写一句邀请或去认识新的画像。不要假装左右方向会随回答随意改变。",
        "钟楼小访客：星灯学院钟楼里的小铜龙把报时铃当成了枕头。可先和它说话或观察铃上的刻度。知识任务可用数数、整点时间、简单加减；不需要攀爬、拆机械或现实工具。帮它找到合适的窝后，铃声揭开一条藏在旧乐谱里的路线；分支去音乐教室听故事或把乐谱送到图书馆。"
    };
    static String seedForPage(String page,SharedPreferences prefs){
        String key="adventureSeed:"+page,seed=prefs.getString(key,"");
        for(String id:IDS)if(id.equals(seed))return seed;
        seed=IDS[Math.floorMod(page.hashCode(),IDS.length)];prefs.edit().putString(key,seed).apply();return seed;
    }
    static String augment(String base,String seed){
        int index=0;for(int i=0;i<IDS.length;i++)if(IDS[i].equals(seed)){index=i;break;}
        return base+"\n\n本页备用故事卡（内部灵感，不是已经发生的事件）\n"+CARDS[index]
            +"\n只有用户愿意探索且没有自己的方向时才使用这张卡。用户问题、明确意愿和本页实际对话优先；已经展开的故事不因这张卡重启。用户暂停探索时保留本页已发生的进度，只回答当前问题。不要把这段卡片内容直接展示在纸上。";
    }
    private AdventureGuide(){}
}
