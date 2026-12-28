package com.nearli.app;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import java.util.Locale;

/** Speaks each maneuver once while foreground guidance is active. */
final class VoiceGuidance {
    private TextToSpeech tts;
    private boolean ready,closed;
    private boolean warned;
    private final Context context;
    private String last="",pending="",pendingId="",language="en-US";
    VoiceGuidance(Context context){
        this.context=context.getApplicationContext();
        tts=new TextToSpeech(this.context,status->{
            if(closed)return;
            if(status!=TextToSpeech.SUCCESS){warn();return;}
            ready=true;
            if(!pending.isEmpty())speak(pending,pendingId,language);
        });
    }
    void speak(String text,String id,String lang){
        if(closed||text.isEmpty()||id.equals(last))return;
        if(!ready){pending=text;pendingId=id;language=lang;return;}
        Locale locale=Locale.forLanguageTag(lang);
        int result=tts.setLanguage(locale);
        if(result<0){warn();return;}
        last=id;pending="";tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,id);
    }
    private void warn(){
        if(warned)return;warned=true;
        android.widget.Toast.makeText(context,Words.t("Voice language is unavailable on this device."),android.widget.Toast.LENGTH_LONG).show();
    }
    void stop(){pending="";last="";if(tts!=null)tts.stop();}
    void close(){closed=true;stop();if(tts!=null){tts.shutdown();tts=null;}}
}
