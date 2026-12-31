package es.kelele.granled;
import java.util.*;
public final class DetectorTest {
 static void eq(Object expected,Object actual){if(!Objects.equals(expected,actual))throw new AssertionError("Expected "+expected+", got "+actual);}
 static String frame(Detector d,String a,String b,String c,String status){return Detector.top(d.frame(new String[]{a,b,c},status,"",true,false));}
 public static void main(String[] args){
  eq(60,Detector.value("T20"));eq(60,Detector.value("TRIPLE 20"));eq(50,Detector.value("BULL"));eq(25,Detector.value("S BULL"));eq(40,Detector.value("D20"));eq(-1,Detector.value("501"));eq(-1,Detector.value("--"));eq(57,Detector.value("57"));eq(60,Detector.value("60 T20"));eq(40,Detector.value("D20 40"));eq(-1,Detector.value("60 S20"));eq(50,Detector.value("50 DBULL"));
  Detector d=new Detector();eq(null,frame(d,"-","-","-",""));eq(null,frame(d,"-","-","-",""));
  eq(null,frame(d,"T20","-","-",""));eq("T20",frame(d,"T20","-","-",""));eq(null,frame(d,"T20","-","-",""));
  frame(d,"T20","T20","-","");eq("T20",frame(d,"T20","T20","-",""));frame(d,"T20","T20","T20","");eq("180",frame(d,"T20","T20","T20",""));eq(null,frame(d,"T20","T20","T20",""));
  eq(null,frame(d,"-","-","-",""));eq(null,frame(d,"-","-","-",""));eq("TURN",frame(d,"-","-","-",""));eq(null,frame(d,"-","-","-",""));
  frame(d,"BULL","-","-","");eq("BULL",frame(d,"BULL","-","-",""));frame(d,"BULL","-","-","BUST");eq("BUST",frame(d,"BULL","-","-","BUST"));eq(null,frame(d,"BULL","-","-","BUST"));
  frame(d,"BULL","-","-","WINNER");eq("WIN",frame(d,"BULL","-","-","WINNER"));
  d.reset();eq(null,Detector.top(d.frame(new String[3],"","501",false,true)));eq(null,Detector.top(d.frame(new String[3],"","501",false,true)));d.frame(new String[3],"","441",false,true);eq("T20",Detector.top(d.frame(new String[3],"","441",false,true)));
  System.out.println("Detector: todas las pruebas superadas");
 }
}
