package cn.local.nightbell;
import java.util.*;
public class Checks {
    private static int count;
    private static void check(boolean ok){if(!ok) throw new AssertionError(count+1); count++;}
    public static void main(String[] args){
        for(int m=0;m<1440;m++) {
            check(Rule.inRange(m,Rule.START,Rule.END,false)==(m>=1260||m<420));
            check(Rule.inRange(m,9*60+15,17*60+40,false)==(m>=555&&m<1060));
            check(Rule.inRange(m,23*60+59,0,false)==(m==1439));
            check(Rule.inRange(m,0,1,false)==(m==0));
            check(Rule.inRange(m,23*60+45,6*60+15,false)==(m>=1425||m<375));
            check(!Rule.inRange(m,120,120,false));
            check(Rule.inRange(m,555,1060,true));
        }
        check("00:00".equals(Rule.clock(0)));
        check("07:05".equals(Rule.clock(425)));
        check("23:59".equals(Rule.clock(1439)));
        Set<String> names=new HashSet<>(Arrays.asList("小鱼","小雨","朋友, A✨"));
        check(Rule.matches(names,"小鱼"));
        check(Rule.matches(names,"小雨"));
        check(Rule.matches(names,"朋友, A✨"));
        check(!Rule.matches(names,"小鱼同学"));
        check(!Rule.matches(names,"群聊: 小鱼"));
        check(!Rule.matches(names,null));
        check(!Rule.valid("微信"));
        check(!Rule.valid("WeChat"));
        check(!Rule.valid("  "));
        check(!Rule.eligible(false,true,"com.tencent.mm",false));
        check(!Rule.eligible(true,true,"example.app",false));
        check(!Rule.eligible(true,true,"com.tencent.mm",true));
        check(!Rule.eligible(true,false,"com.tencent.mm",false));
        check(Rule.eligible(true,true,"com.tencent.mm",false));
        Rule r=new Rule();
        check(r.fresh("1",10));
        check(r.fresh("2",10));
        check(!r.fresh("1",10));
        check(r.fresh("1",11));
        check(!r.fresh("2",10));
        System.out.println("Passed "+count+" checks");
    }
}
