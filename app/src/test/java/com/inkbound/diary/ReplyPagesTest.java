package com.inkbound.diary;

import android.graphics.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ReplyPagesTest {
    private Paint pen(){Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setTypeface(Typeface.createFromAsset(RuntimeEnvironment.getApplication().getAssets(),"fonts/LongCang-Regular.ttf"));return p;}
    @Test public void everySegmentFitsAcrossPhoneTabletAndRotatedReply(){
        String text="我推开温室的小门，银叶草探出了叶尖。\n\n".repeat(16)+"abcdefghijklmnopqrstuvwx0123456789".repeat(5)+"，你想先看看哪一盆？🌙";
        float[][] sizes={{720,1280,2},{780,1688,2},{800,1280,1},{600,960,2}};
        for(float[] size:sizes)for(int rotation:new int[]{0,90,180,270}){
            float w=size[0],h=size[1],density=size[2],safeW=w*.84f,safeH=Math.min(h*.90f,h-90*density)-h*.10f;
            float logicalW=rotation%180==0?w:h,logicalH=rotation%180==0?h:w;
            float font=Math.min((w/density>=600?72:38)*density,Math.min(logicalW*.091f,logicalH*.105f));Paint p=pen();
            ReplyPages plan=new ReplyPages(text,p,(rotation%180==0?safeW:safeH)-font*.30f,rotation%180==0?safeH:safeW,font);
            StringBuilder restored=new StringBuilder();assertTrue(plan.pages.size()>1);
            for(ReplyPages.Page page:plan.pages){restored.append(page.text);assertTrue(page.lines.size()<=plan.maxLines);
                float block=(page.lines.size()-1)*plan.lineHeight+plan.bottom-plan.top;assertTrue(block<=plan.height+.01f);
                for(ReplyPages.Line line:page.lines){assertTrue(p.measureText(page.text,line.start,line.end)<=plan.width+.01f);assertTrue(line.advance<=plan.width+.01f);}
                assertFalse(Character.isLowSurrogate(page.text.charAt(0)));assertFalse(Character.isHighSurrogate(page.text.charAt(page.text.length()-1)));
            }
            assertEquals(plan.text,restored.toString());
            System.out.println((int)w+"x"+(int)h+" density="+density+" rotation="+rotation+" capacity="+plan.estimatedCharacters+" rows="+plan.maxLines);
        }
    }
    @Test public void sentenceBreaksArePreferredAndNoPageIsBlank(){
        Paint p=pen();ReplyPages plan=new ReplyPages("这是一个完整的句子。".repeat(30)+"你想先去哪里？",p,560,700,60);
        for(int i=0;i<plan.pages.size()-1;i++)assertTrue(plan.pages.get(i).text.endsWith("。"));
        ReplyPages whitespace=new ReplyPages("\n\n你好。\n\n\n你想去哪里？\n",p,560,700,60);
        for(ReplyPages.Page page:whitespace.pages)assertFalse(page.text.trim().isEmpty());
    }
    @Test public void rotatedPaperKeepsShortSentencesWholeRatherThanFillingWithHalfTheNext(){
        String opening="猫头鹰把半封信放在窗台上。信封里藏着一把银钥匙，钥匙齿间漏出细小的月光。";
        String rest="我们沿着画像走廊向前走，一位骑士告诉我，温室里的银叶草正在等一个帮手。你想先看看哪一处？";
        ReplyPages plan=new ReplyPages(opening+rest,pen(),950,604,75.6f);
        assertEquals(opening,plan.pages.get(0).text);
    }
    @Test public void closingQuestionIsPreservedOrAddedWithoutDroppingContent(){
        assertEquals("391。\n接下来，你想问什么？",ReplyEnding.withQuestion("391。"));
        assertEquals("想看算法吗？",ReplyEnding.withQuestion("想看算法吗？"));
        assertEquals("它问：“你想去哪？”",ReplyEnding.withQuestion("它问：“你想去哪？”"));
        assertEquals("",ReplyEnding.withQuestion("  "));
    }
}
