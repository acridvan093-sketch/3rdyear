package com.ridvan.fitx;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        Button startbutton=findViewById(R.id.startbutton);
        startbutton.setOnClickListener(view -> {
            Toast.makeText(this,"Starting Workout", Toast.LENGTH_SHORT).show();
            Intent openCamera=new Intent(MainActivity.this,cameraActivity.class);
            startActivity(openCamera);
        });

        TextView leveltext=findViewById(R.id.levelId);
        TextView xptext=findViewById(R.id.xpId);
        TextView titletext=findViewById(R.id.titleId);


        int level=1;
        String title="";
        int xp=100000,xpcap=100;
        while (xp>=xpcap && level<10){
            xp=xp-xpcap;
            level++;
            xpcap=xpcap+(xpcap/3);

        }
        if(level<=2){
          title="Fitness Rookie";

        }else if(level<=4){
            title="Beginner";
        }else if(level<=6){
            title="Intermediate";
        }else if(level<=8){
            title="Pro";
        }else{
            title="Expert";
        }

        leveltext.setText("Level"+ level);
        titletext.setText(title);
        ProgressBar progressBar=findViewById(R.id.xpprogressBar);
        progressBar.setMax(xpcap);
        progressBar.setProgress(xp);
        if(xp<=xpcap){
        xptext.setText(xp+"/"+xpcap);}
        else{
            xptext.setText(xpcap+"/"+xpcap);
        }



        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.homelayout), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
    }
}