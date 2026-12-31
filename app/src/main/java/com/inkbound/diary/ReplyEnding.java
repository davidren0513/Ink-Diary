package com.inkbound.diary;

/** Rare fallback when the generated response omits the requested closing invitation. */
final class ReplyEnding {
    /** Keep the final question, including choices joined by commas or visual line breaks. */
    static String closingQuestion(String text){
        String ending=text.trim().replaceAll("[\\s”’」』）)\\\"']+$", "");
        if(!ending.endsWith("？")&&!ending.endsWith("?"))return "";
        int start=ending.length()-2;
        while(start>=0&&"。！？!?；;.:：".indexOf(ending.charAt(start))<0)start--;
        return ending.substring(start+1).replaceAll("^[\\s“‘「『\\\"]+", "").replaceAll("\\s+", " ").trim();
    }
    static String withQuestion(String text){
        String trimmed=text.trim();if(trimmed.isEmpty())return trimmed;
        String ending=trimmed.replaceAll("[\\s”’」』）)\\\"']+$", "");
        if(ending.endsWith("？")||ending.endsWith("?"))return trimmed;
        return trimmed+"\n接下来，你想问什么？";
    }
    private ReplyEnding(){}
}
