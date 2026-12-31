package com.inkbound.diary;

/** Deliberately short questions: one small thought per page, including sideways handwriting. */
final class FirstMeeting {
    static String question(int step,boolean skipped){
        if(step<=0)return "我是书中的精灵。\n等你的墨迹很久了。\n该如何称呼你？";
        if(step==1)return (skipped?"那就留作秘密。":"铜灯记住你了。")+"\n你度过几个春天？";
        return (skipped?"年岁留作秘密。":"再告诉我：")+"\n你是男巫、女巫，\n还是别的身份？";
    }
    static final String READY="书页认得你了。\n想先问问题，\n还是去星灯学院看看？";
    private FirstMeeting(){}
}
