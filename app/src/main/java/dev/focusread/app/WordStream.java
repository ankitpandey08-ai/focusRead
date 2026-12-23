package dev.focusread.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Matches successive visible text snapshots. All state lives in the current reading session. */
final class WordStream {
    enum Change { SAME, NEW, MORE, REVISED, CLEARED }
    private static final int LIMIT = 4096;
    private String[] last = new String[0];
    private boolean primed, blank;
    private int prompt;
    private final List<String> words = new ArrayList<>();
    private int current = -1;

    static String[] split(String s) {
        String plain = s.replaceAll("[\\p{Z}\\s\\u200B\\uFEFF]+"," ").trim();
        return plain.isEmpty() ? new String[0] : plain.split(" ");
    }
    int size() { return words.size(); }
    int index() { return current; }
    String at(int relative) {
        int i = current + relative;
        return current < 0 || i < 0 || i >= size() ? "" : words.get(i);
    }
    boolean canAdvance() { return current + 1 < size(); }
    boolean advance() { if (!canAdvance()) return false; current++; return true; }
    void back() { if (current > 0) current--; }
    void rewind() { current = -1; }
    int delay(int wpm) {
        String s = at(0);
        double units = 1.0 + (current == 0 ? .25 : 0);
        if (s.matches(".*[.!?।。！？][”’\"')]*$")) units += .55;
        else if (s.matches(".*[,，:;]$")) units += .22;
        return (int)(units*60000/Math.max(60, wpm));
    }
    void clear() {
        primed = blank = false; prompt = 0; last = new String[0]; words.clear(); current=-1;
    }

    private static String key(String s) {
        String k = s.toLowerCase(Locale.ROOT).replaceAll("[\\p{Punct}“”‘’…]+$","");
        return k.isEmpty() ? s : k;
    }
    private static boolean eq(String a,String b) {
        return a.equals(b) || key(a).equals(key(b));
    }
    private static int overlap(String[] a, String[] b) {
        // KMP finds the longest suffix of a that is also a prefix of b.
        if(a.length==0 || b.length==0) return 0;
        String[] pattern = new String[b.length];
        for(int i=0;i<b.length;i++) pattern[i]=key(b[i]);
        int[] skip=new int[b.length];
        for(int i=1,k=0;i<pattern.length;i++){
            while(k>0&&!pattern[i].equals(pattern[k])) k=skip[k-1];
            if(pattern[i].equals(pattern[k])) k++;
            skip[i]=k;
        }
        int k=0;
        for(int i=Math.max(0,a.length-b.length);i<a.length;i++){
            String s=key(a[i]);
            while(k>0 && (k==pattern.length||!pattern[k].equals(s)))k=skip[k-1];
            if(k<pattern.length&&pattern[k].equals(s)) k++;
        }
        return k;
    }
    private Change append(String[] src,int from,int to,boolean fresh) {
        if(fresh){words.clear();current=-1;}
        for(int i=from;i<to;i++) words.add(src[i]);
        if(words.size()>LIMIT){
            int cut=words.size()-LIMIT;words.subList(0,cut).clear();current=Math.max(-1,current-cut);
        }
        if(fresh)return size()==0?Change.CLEARED:Change.NEW;
        return to>from ? Change.MORE : Change.SAME;
    }

    Change update(String text, int promptKey, boolean onlyChanges) {
        String[] now = split(text);
        boolean first = !primed;
        primed=true;
        boolean newTurn=promptKey!=0 && promptKey!=prompt;
        if(promptKey!=0) prompt=promptKey;
        if(first||newTurn){
            last=now;blank=now.length==0;
            if(first&&onlyChanges)return Change.SAME;
            return append(now,0,now.length,true);
        }
        if(now.length==0){blank=true;return Change.SAME;}
        String[] old=last;last=now;
        boolean wasBlank=blank;blank=false;
        if(Arrays.equals(old,now))return Change.SAME;
        if(old.length==0||wasBlank)return append(now,0,now.length,true);
        int common=0, n=Math.min(old.length,now.length);
        while(common<n&&eq(old[common],now[common]))common++;
        boolean revised=false;
        if(common==old.length && size()>0 && eq(words.get(size()-1),old[common-1])){
            revised=!old[common-1].equals(now[common-1]);
            words.set(size()-1,now[common-1]);
        }
        // A text node can end partway through a streamed word.
        if(common==old.length-1 && common<now.length && now[common].startsWith(old[common])){
            if(size()>0 && eq(words.get(size()-1),old[common])){
                words.set(size()-1,now[common]);revised=true;
            }
            common++;
        }
        if(common==old.length){
            Change change=append(now,common,now.length,false);
            return revised&&change==Change.SAME ? Change.REVISED : change;
        }
        if(common==now.length){
            last=old; // A temporary truncation should not replay the returned lines.
            return Change.SAME;
        }
        int shared=overlap(old,now);
        if(shared>=2 || (shared==1 && n<=3)){
            if(shared==now.length) return Change.SAME;
            return append(now,shared,now.length,false);
        }
        int suffix=0;
        while(suffix<n-common && eq(old[old.length-1-suffix],now[now.length-1-suffix]))suffix++;
        if(suffix>0 && common+suffix==old.length)
            return append(now,common,now.length-suffix,false);
        if(suffix>=2 && common+suffix>=n-1) return Change.SAME;
        if(common>=2 && (common>=n-2||common>=n*.65)){
            int cut=old.length-common;
            if(cut<=size() && eq(words.get(size()-1),old[old.length-1])){
                words.subList(size()-cut,size()).clear();
                current=Math.min(current,size()-1);
            }
            return append(now,common,now.length,false);
        }
        return append(now,0,now.length,true);
    }
}
