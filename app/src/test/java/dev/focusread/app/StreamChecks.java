package dev.focusread.app;

import java.util.Objects;
import static dev.focusread.app.WordStream.Change.*;

public final class StreamChecks {
    static int checks;
    private static void check(Object expected,Object actual){
        checks++;
        if(!Objects.equals(expected,actual))throw new AssertionError("Check "+checks+" expected "+expected+" got "+actual);
    }
    static String drain(WordStream s){
        StringBuilder b=new StringBuilder();
        while(s.advance()){if(b.length()>0)b.append(" ");b.append(s.at(0));}
        return b.toString();
    }
    public static void main(String[] args){
        WordStream s=new WordStream();
        check(NEW,s.update("Air scatters blue",42,false));
        check(true,s.advance());check("",s.at(-1));check("Air",s.at(0));check("scatters",s.at(1));
        check(true,s.advance());check("Air",s.at(-1));check("scatters",s.at(0));check("blue",s.at(1));
        check(SAME,s.update("Air  scatters\nblue",42,false));check("blue",drain(s));
        check(false,s.advance());check("",s.at(1));
        check(MORE,s.update("Air scatters blue light more than red light.",42,false));
        check("light",s.at(1));check("light more than red light.",drain(s));
        check(true,s.delay(100)>s.delay(250));
        check(CLEARED,s.update("",43,false));check("",s.at(0));
        check(NEW,s.update("Sunlight travels",43,false));check("Sunlight travels",drain(s));
        check(MORE,s.update("Sunlight travels through more air.",43,false));check("through more air.",drain(s));
        check(NEW,s.update("Completely different content",43,false));
        check("Completely different content",drain(s));
        check(NEW,s.update("New question",44,false));s.advance();
        check(NEW,s.update("Fresh answer",45,false));check("Fresh answer",drain(s));
        s.clear();
        check(SAME,s.update("Previous answer",0,true));check(0,s.size());
        check(MORE,s.update("Previous answer Some new text",0,true));check("Some new text",drain(s));
        s.clear();
        check(NEW,s.update("One two three four",0,false));check("One two three four",drain(s));
        check(MORE,s.update("three four five six",0,false));check("five six",drain(s));
        check(MORE,s.update("five six seven seven",0,false));check("seven seven",drain(s));
        s.clear();s.update("A fast stre",0,false);check("A fast stre",drain(s));
        check(REVISED,s.update("A fast stream",0,false));check("stream",s.at(0));
        check(MORE,s.update("A fast stream, in progress.",0,false));
        check("stream,",s.at(0));check("in progress.",drain(s));
        s.back();check("in",s.at(0));check("stream,",s.at(-1));check("progress.",s.at(1));
        s.rewind();check("A fast stream, in progress.",drain(s));
        s.clear();s.update("Hello 👋 नमस्ते दुनिया",0,false);check("Hello 👋 नमस्ते दुनिया",drain(s));
        s.clear();s.update("Static intro Footer",0,false);drain(s);
        check(MORE,s.update("Static intro New line Footer",0,false));check("New line",drain(s));
        s.clear();check(SAME,s.update("",0,true));check(NEW,s.update("First word",0,true));
        check("First word",drain(s));check(SAME,s.update("First word",0,true));check("",drain(s));
        s.clear();StringBuilder a=new StringBuilder();for(int i=0;i<4200;i++)a.append(i).append(" ");
        s.update(a.toString(),0,false);check(4096,s.size());s.advance();check("104",s.at(0));
        System.out.println(checks+" checks passed");
    }
}
