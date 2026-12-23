package dev.focusread.fixture;

import android.app.Activity;
import android.content.Intent;
import android.os.*;
import android.view.*;
import android.widget.*;

public class Sample extends Activity {
    TextView prompt,reply;
    Handler h=new Handler(Looper.getMainLooper());
    int turn=0;
    String[][] series={
        {"Why blue?","Air scatters"," blue light more"," than red light."},
        {"At sunset?","Sunlight travels"," through more air"," near the horizon."}};
    @Override public void onCreate(Bundle b){
        super.onCreate(b);LinearLayout column=new LinearLayout(this);column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(24,35,24,20);
        prompt=new TextView(this);prompt.setText("A rainbow?");prompt.setTextSize(17);
        LinearLayout.LayoutParams right=new LinearLayout.LayoutParams(-2,-2);right.gravity=Gravity.RIGHT;
        column.addView(prompt,right);
        reply=new TextView(this);reply.setText("Sunlight bends inside raindrops. The colors spread out into a rainbow.");
        reply.setTextColor(0xff102632);reply.setTextSize(19);reply.setPadding(0,26,0,0);
        column.addView(reply,new LinearLayout.LayoutParams(-1,0,1));
        Button send=new Button(this);send.setText("Send next question");send.setOnClickListener(v->stream());
        column.addView(send,-1,-2);setContentView(column);
    }
    void stream(){
        h.removeCallbacksAndMessages(null);String[] data=series[turn++%2];
        prompt.setText(data[0]);reply.setText("Thinking…");
        h.postDelayed(()->reply.setText(data[1]),1100);
        h.postDelayed(()->reply.append(data[2]),3400);
        h.postDelayed(()->reply.append(data[3]),5800);
    }
    @Override public void onDestroy(){h.removeCallbacksAndMessages(null);super.onDestroy();}
}
