package ban.chat;

import static ban.chat.BanChat.*;
import static ban.chat.Store.*;
import java.awt.*;
import java.awt.font.*;
import java.awt.geom.*;
import java.awt.image.*;
import java.text.*;
import java.time.*;
import java.util.*;
import java.util.List;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.client.gui.components.Whence;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

final class Desktop {
 static final Identifier ID=Identifier.fromNamespaceAndPath("banchat","desktop");
 static final int WHITE=0xffffff, PANEL=0x17212b, INK=0xf5f7fa, GRAY=0x879bad, BLUE=0x63b6f4, DIM=0xb5bac1, DARK=0x313338;
 static Font font(String file,int style){
   try(var in=Desktop.class.getResourceAsStream("/assets/banchat/font/"+file+".ttf")){return Font.createFont(Font.TRUETYPE_FONT,in);}
   catch(Exception e){return new Font("SansSerif",style,14);}
 }
 static final Font NORMAL=font("sans",0),BOLD=font("bold",1);
 final Inbox p; final int W,H,left,rail,bar,scale;final boolean dc;
 final BufferedImage canvas;
 DynamicTexture texture;
 Graphics2D g;
 int x,y,bottom,smileX,smileY;
 long last;int state;
 List<Panel.Hit> areas=List.of();
 String tooltip="";
 Desktop(Inbox screen){
   p=screen;dc=p.discord();
   int physical=mc().getWindow().getGuiScale();
   // Use framebuffer pixels at ordinary resolutions. Bound the dynamic texture on high-DPI displays.
   int minScale=Math.max(1,(760+p.width-1)/p.width);
   scale=Math.clamp(physical,minScale,Math.max(minScale,1920/p.width));
   W=p.width*scale; H=p.height*scale;
   rail=dc?60:0;left=dc?Math.clamp(W/3,268,332):Math.clamp(W*32/100,245,390);
   bar=dc?76:54;
   canvas=new BufferedImage(W,H,BufferedImage.TYPE_INT_ARGB);
   p.split=left/scale;
 }
 void close(){if(texture!=null){mc().getTextureManager().release(ID);texture=null;}}
 void render(GuiGraphicsExtractor gg,int mx,int my){
    x=mx*scale;y=my*scale;
    long now=System.currentTimeMillis();
    int hover=-1;
    for(int i=areas.size()-1;i>=0;i--)if(areas.get(i).has(mx,my)){hover=i;break;}
    int key=Objects.hash(hover,p.active,p.mode,p.query,p.input.getValue(),p.field().cursor(),p.field().getSelectedText(),p.search.getCursorPosition(),p.getFocused(),p.popup,p.stars,p.scroll,p.offset,p.active==null?0:p.active.messages.size(),book.threads.size(),dirty,until);
    if(texture==null||key!=state||now-last>=350){
      state=key;last=now;
      g=canvas.createGraphics();
      try{
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        draw();
        areas=List.copyOf(p.hits);tooltip=p.hint;
      }finally{g.dispose();}
      if(texture==null){texture=new DynamicTexture("Ban Chat",W,H,false);mc().getTextureManager().register(ID,texture);}
      int[] pixels=((DataBufferInt)canvas.getRaster().getDataBuffer()).getData();
      var image=texture.getPixels();
      for(int j=0,k=0;j<H;j++)for(int i=0;i<W;i++)image.setPixel(i,j,pixels[k++]);
      texture.upload();
    }else{p.hits.addAll(areas);p.hint=tooltip;}
    gg.blit(ID,0,0,p.width,p.height,0,1,0,1);
 }
 void fill(int l,int t,int w,int h,int radius,int color){
   g.setColor(new Color(color));g.fillRoundRect(l,t,w,h,radius*2,radius*2);
 }
 void line(int a,int b,int c,int d,int rgb){g.setColor(new Color(rgb));g.drawLine(a,b,c,d);}
 Font face(int size){return(size<0?BOLD:NORMAL).deriveFont((float)Math.abs(size));}
 int width(String s,int size){return g.getFontMetrics(face(size)).stringWidth(s);}
 String cut(String s,int size,int max){
   if(width(s,size)<=max)return s;
   int end=0;
   while(end<s.length()){int next=s.offsetByCodePoints(end,1);if(width(s.substring(0,next)+"…",size)>max)break;end=next;}
   return s.substring(0,end)+"…";
 }
 void label(String s,int xx,int yy,int size,int color){
   g.setColor(new Color(color));g.setFont(face(size));g.drawString(s,xx,yy);
 }
 boolean hit(int a,int t,int w,int h,String tip,Runnable click,Runnable alt){
   return p.hit(Math.round((float)a/scale),Math.round((float)t/scale),Math.round((float)w/scale),Math.round((float)h/scale),tip,click,alt);
 }
 void icon(String id,int cx,int cy,int size,int color,String tip,Runnable click){
   boolean over=hit(cx-15,cy-15,30,30,tip,click,null);
   DesktopIcon.draw(g,id,cx,cy,size,over?(dc?WHITE:BLUE):color);
 }
 void avatar(String name,int xx,int yy,int d,boolean status){
   int[] a=opts.heads?heads.get(name):null;
   if(a==null){
      int color=new int[]{0x60a5df,0x9a80d4,0x53b88c,0xe48760,0xd66e9d,0x5865f2}[Math.floorMod(name.hashCode(),6)];
      fill(xx,yy,d,d,d/2,color);String letter=name.substring(0,1).toUpperCase(Locale.ROOT);
      label(letter,xx+(d-width(letter,d/2))/2,yy+d*2/3,d/2,WHITE);
   }else{
      var im=new BufferedImage(8,8,BufferedImage.TYPE_INT_ARGB);im.setRGB(0,0,8,8,a,0,8);
      g.setPaint(new TexturePaint(im,new Rectangle(xx,yy,d,d)));g.fill(new Ellipse2D.Double(xx,yy,d,d));
   }
   if(status){
      boolean on=online(name)||name.equalsIgnoreCase(self());
      fill(xx+d-13,yy+d-13,15,15,8,0x2b2d31);fill(xx+d-10,yy+d-10,9,9,5,on?0x23a55a:0x80848e);
      if(!on)fill(xx+d-8,yy+d-8,5,5,3,0x2b2d31);
   }
 }
 void draw(){
   fill(0,0,W,H,0,dc?DARK:PANEL);
   if(!dc)Wallpaper.draw(g,left,bar,W-left,H-bar);
   sidebar();ThreadData t=p.active;
   if(t==null){
     String title="Выберите чат или начните диалог";int mid=(W+left)/2;
     fill(mid-134,H/2-19,268,38,19,dc?0x5865f2:0x294058);
     label(title,mid-width(title,-14)/2,H/2+5,-14,WHITE);
     hit(mid-134,H/2-19,268,38,"Новый диалог",p::newChat,null);return;
   }
   header(t);editor(t);messages(t);
 }
 void sidebar(){
   int start=bar;
   int sw=left-rail;
   fill(0,0,left,H,0,dc?0x2b2d31:PANEL);
   if(dc){
     fill(0,0,W,28,0,0x25262b);fill(0,28,rail,H-28,0,0x1e1f22);
     String title=p.active==null?"Личные сообщения":p.active.name;
     label(title,(W-width(title,-13))/2,19,-13,0xdedfe2);
     icon("close",W-18,14,17,DIM,"Закрыть",p::onClose);
     fill(9,36,42,42,13,0x5865f2);fill(-4,40,8,33,4,WHITE);
     icon("discord",30,57,27,WHITE,"Все сообщения",()->{p.mode=0;p.search.setValue("");});
     line(15,86,45,86,0x38393d);
     int ry=96;
     for(var thread:book.threads.values().stream().filter(t->t.unread>0||t.pinned).sorted(Comparator.comparingLong(ThreadData::last).reversed()).toList()){
       if(ry>H-175)break;
       avatar(thread.name,10,ry,40,false);hit(8,ry,44,42,thread.name,()->p.choose(thread.name),null);
       if(thread.unread>0)badge(54,ry+33,thread.unread,0xf23f43);
       ry+=50;
     }
     fill(10,ry,40,40,14,DARK);icon("plus",30,ry+20,24,0x43bc86,"Новый диалог",p::newChat);
     icon("archive",30,ry+67,22,DIM,"Архив",p::archive);
     line(rail,bar-1,left,bar-1,0x202125);
     boolean hover=hit(rail+8,bar+9,sw-16,40,"Игроки онлайн",p::newChat,null);
     if(hover||p.mode==1)fill(rail+8,bar+9,sw-16,40,6,0x404249);
     DesktopIcon.draw(g,"friends",rail+30,bar+29,22,DIM);
     label("Игроки",rail+53,bar+34,-15,0xdbdee1);
     hover=hit(rail+8,bar+51,sw-16,40,"Архив",p::archive,null);
     if(hover||p.mode==2)fill(rail+8,bar+51,sw-16,40,6,0x404249);
     DesktopIcon.draw(g,"inbox",rail+30,bar+71,21,DIM);label("Архив",rail+53,bar+76,-15,DIM);
     label(p.mode==1?"В СЕТИ":p.mode==2?"АРХИВ":"ЛИЧНЫЕ СООБЩЕНИЯ",rail+17,bar+118,-12,DIM);
     icon("plus",left-22,bar+113,17,DIM,"Начать диалог",p::newChat);start=bar+130;
   }else{
     icon(p.mode==0?"menu":"back",26,27,24,0x8696a5,p.mode==0?"Настройки":"Назад",()->{if(p.mode==0)p.settings();else{p.mode=0;p.query="";p.rebuild();}});
     icon("pen",left-23,27,21,GRAY,"Новый диалог",p::newChat);
     if(p.mode!=1){
       boolean over=hit(0,bar,left,38,"Архив",p::archive,null);
       if(over)fill(0,bar,left,38,0,0x202b36);
       DesktopIcon.draw(g,"archive",32,bar+19,20,GRAY);label(p.mode==2?"Все чаты":"Архив",65,bar+24,14,GRAY);start+=38;
     }
   }
   int sx=dc?rail+10:51, sy=dc?38:10, ww=dc?sw-20:left-93;
   fill(sx,sy,ww,dc?28:34,dc?5:17,dc?0x1e1f22:0x242f3d);
   if(p.search.isFocused()&&!dc){g.setColor(new Color(BLUE));g.drawRoundRect(sx,sy,ww,34,34,34);}
   int txtY=sy+(dc?19:22);
   String placeholder=p.mode==1?"Ник игрока":dc?"Найти или начать беседу":"Поиск";
   String search=p.query;
   if(search.isEmpty())label(cut(placeholder,14,ww-20),sx+12,txtY,14,dc?0x9b9ea7:GRAY);
   else label(cut(search,14,ww-24),sx+12,txtY,14,dc?WHITE:INK);
   if(p.search.isFocused()){int cx=sx+11+Math.min(ww-20,width(search.substring(0,p.search.getCursorPosition()),14));line(cx,txtY-13,cx,txtY+2,dc?WHITE:BLUE);}
   hit(sx,sy,ww,34,"",()->{p.setFocused(p.search);int closest=0;
      while(closest<search.length()&&width(search.substring(0,closest+1),14)<x-sx-9)closest++;
      p.search.moveCursorTo(closest,false);},null);
   List<ThreadData> rows=p.rows();
   int rh=dc?(opts.compact?36:44):(opts.compact?52:64);
   int count=Math.max(1,(H-start-(dc?64:0))/rh);
   p.offset=Math.clamp(p.offset,0,Math.max(0,rows.size()-count));
   for(int i=p.offset;i<Math.min(rows.size(),p.offset+count);i++){
     ThreadData t=rows.get(i);int yy=start+(i-p.offset)*rh,cy=yy+rh/2;
     boolean chosen=t==p.active;
     boolean hover=hit(rail+2,yy,sw-4,rh,"",()->p.select(t),()->{if(p.mode!=1){t.pinned=!t.pinned;dirty=true;}});
     if(dc){
       if(chosen||hover)fill(rail+8,yy,sw-16,rh-2,6,chosen?0x404249:0x35373c);
       avatar(t.name,rail+16,cy-16,32,true);
       label(cut(t.name,15,sw-92),rail+59,cy+5,15,chosen||t.unread>0?WHITE:DIM);
       if(t.unread>0)badge(left-14,cy,t.unread,0xf23f43);
       else if(t.pinned)DesktopIcon.draw(g,"pin",left-24,cy,16,DIM);
     }else{
       if(chosen||hover)fill(0,yy,left,rh,0,chosen?0x2b5278:0x202b36);
       int d=opts.compact?40:48;
       avatar(t.name,10,cy-d/2,d,false);
       if(online(t.name)){fill(d-2,cy+d/2-13,14,14,7,WHITE);fill(d,cy+d/2-11,10,10,5,0x42bc65);}
       label(cut(t.name,-15,left-137),67,cy-5,-15,chosen?WHITE:INK);
       if(t.last()>0){
          String time=Inbox.CLOCK.format(Instant.ofEpochMilli(t.last()));
          label(time,left-12-width(time,12),cy-5,12,chosen?WHITE:GRAY);
          if(t.messages.getLast().out)DesktopIcon.draw(g,"check",left-54,cy-10,15,chosen?WHITE:0x6ab3f3);
       }
       String preview=p.mode==1?(online(t.name)?"в сети":"по нику"):!t.draft.isBlank()?"Черновик: "+t.draft:t.messages.isEmpty()?"":filtered(t.messages.getLast().text);
       label(cut(opts.discreet?"•••":preview.replace('\n',' '),14,left-105),67,cy+17,14,chosen?WHITE:GRAY);
       if(t.unread>0)badge(left-11,cy+12,t.unread,t.muted?0xbfc5c9:0x5288c1);
       else if(t.pinned)DesktopIcon.draw(g,"pin",left-21,cy+11,15,chosen?WHITE:0xa4a9af);
     }
   }
   if(rows.isEmpty())label(p.mode==1?"Введите ник игрока":"Нет диалогов",rail+22,start+26,14,GRAY);
   if(dc){
     fill(7,H-61,left-14,54,8,0x232428);
     avatar(self(),16,H-51,34,true);label(cut(self(),-14,left-175),60,H-37,-14,WHITE);label("В сети",60,H-20,12,DIM);
     icon(opts.sound?"bell":"mute",left-96,H-34,20,DIM,"Звук уведомлений",()->{opts.sound=!opts.sound;Store.save(BanChat.settings,opts);});
     icon("inbox",left-60,H-34,20,DIM,"Архив",p::archive);
     icon("settings",left-25,H-34,21,DIM,"Настройки",p::settings);
   }
 }
 void badge(int right,int cy,int count,int rgb){String s=count>99?"99+":""+count;int w=Math.max(20,width(s,-12)+10);fill(right-w,cy-10,w,20,10,rgb);label(s,right-(w+width(s,-12))/2,cy+4,-12,WHITE);}
 void header(ThreadData t){
   int cy=bar-25;
   String status=p.presence(t.name);
   if(dc){
     avatar(t.name,left+15,cy-13,26,true);
     label(t.name,left+51,cy+(status.length()>10||PepeLand.connected()?-1:5),-16,WHITE);
     if(status.length()>10||PepeLand.connected())label(cut(status,12,W-left-200),left+51,cy+15,12,DIM);
     line(left,bar-1,W,bar-1,0x242529);
     icon("phone",W-130,cy,21,DIM,"Пригласить в Simple Voice Chat",()->invite(t.name));
     icon("pin",W-95,cy,21,p.stars?WHITE:DIM,"Избранное",()->{p.stars=!p.stars;p.scroll=0;});
   }else{
     label(t.name,left+17,22,-15,INK);
     label(cut(status,14,W-left-148),left+17,42,14,online(t.name)?BLUE:GRAY);
     icon("phone",W-67,cy,23,GRAY,"Пригласить в Simple Voice Chat",()->invite(t.name));
     line(left,0,left,H,0x101923);
   }
   hit(left+4,bar-48,W-left-155,45,"Обновить скин",()->{if(opts.heads)heads.refresh(t.name);},null);
   icon("search",W-(dc?60:110),cy,22,dc?DIM:GRAY,"Найти сообщение",()->p.setFocused(p.search));
   icon("dots",W-24,cy,23,dc?DIM:GRAY,"Действия",()->p.toggle("menu"));
 }
 record Row(TextLayout line,int start,int end){}
 List<Row> wrap(String raw,int size,int max,boolean md){
   List<Row> lines=new ArrayList<>();
   int pos=0;
   for(String part:raw.split("\n",-1)){
     Component c=md?Compose.render(part,opts.markdown):Component.literal(part);
     String value=c.getString();
     AttributedString attr=new AttributedString(value.isEmpty()?" ":value);
     attr.addAttribute(TextAttribute.FONT,face(size));
     if(md){
       int[] at={0};
       c.visit((style,str)->{
         int a=at[0],b=a+str.length();at[0]=b;
         if(b>a){
           Font f=face(style.isBold()?-size:size);
           if(style.isItalic())f=f.deriveFont(Font.ITALIC);
           attr.addAttribute(TextAttribute.FONT,f,a,b);
           if(style.isUnderlined())attr.addAttribute(TextAttribute.UNDERLINE,TextAttribute.UNDERLINE_ON,a,b);
           if(style.isStrikethrough())attr.addAttribute(TextAttribute.STRIKETHROUGH,true,a,b);
           if(style.getColor()!=null)attr.addAttribute(TextAttribute.FOREGROUND,new Color(dc?0x70d8fc:0x78c5ff),a,b);
         }
         return Optional.empty();
       },net.minecraft.network.chat.Style.EMPTY);
     }
     for(int i=0;i<value.length();){
       int cp=value.codePointAt(i),n=i+Character.charCount(cp);
       if(!NORMAL.canDisplay(cp))attr.addAttribute(TextAttribute.FONT,new Font("Dialog",0,size),i,n);
       i=n;
     }
     var measure=new LineBreakMeasurer(attr.getIterator(),g.getFontRenderContext());
     do{
       int begin=measure.getPosition();
       var layout=measure.nextLayout(Math.max(50,max));
       lines.add(new Row(layout,pos+begin,pos+Math.min(value.length(),measure.getPosition())));
     }while(measure.getPosition()<value.length());
     pos+=part.length()+1;
   }
   return lines;
 }
 void editor(ThreadData t){
   int xx=left+(dc?61:50), end=W-(dc?96:87);
   String draft=p.input.getValue();var lines=wrap(draft,15,end-xx,false);
   int cursor=p.field().cursor(),cur=0;
   for(int i=0;i<lines.size();i++)if(lines.get(i).start<=cursor)cur=i;
   int n=Math.min(4,lines.size()),first=Math.max(0,cur-n+1);
   int h=48+(n-1)*20;
   bottom=H-h-(dc?20:0);
   if(dc)fill(left+13,bottom,W-left-26,h,10,0x383a40);
   else fill(left,bottom,W-left,h,0,PANEL);
   int yy=bottom+29;
   if(draft.isEmpty())label(cut(dc?"Написать @"+t.name:"Написать сообщение…",15,end-xx),xx,yy,15,dc?0x96999f:0x999999);
   for(int i=first;i<first+n;i++){
     Row row=lines.get(i);int base=yy+(i-first)*20;
     if(p.input.isFocused()&&p.field().hasSelection()){
       int anchor=((ban.chat.mixin.SelectionAccess)p.field()).banChat$anchor();
       int a=Math.max(Math.min(anchor,cursor),row.start),b=Math.min(Math.max(anchor,cursor),row.end);
       if(a<b){g.setColor(new Color(dc?0x4765a6:0x375f88));g.fill(AffineTransform.getTranslateInstance(xx,base).createTransformedShape(row.line.getLogicalHighlightShape(a-row.start,b-row.start)));}
     }
     g.setColor(new Color(dc?0xdbdee1:INK));row.line.draw(g,xx,base);
     if(p.input.isFocused()&&i==cur){
       int cx=xx+Math.round(row.line.getCaretInfo(TextHitInfo.leading(Math.clamp(cursor-row.start,0,row.end-row.start)))[0]);
       line(cx,base-14,cx,base+3,dc?WHITE:BLUE);
     }
     hit(xx-4,base-16,end-xx+8,20,"",()->{
        p.setFocused(p.input);int at=row.line.hitTestChar(x-xx,0).getInsertionIndex();p.field().seekCursor(Whence.ABSOLUTE,Math.min(row.end,row.start+at));
     },null);
   }
   int cy=bottom+h-24;smileX=W-(dc?74:63);smileY=cy;
   if(dc)fill(left+27,cy-10,20,20,10,DIM);
   icon(dc?"plus":"clip",left+(dc?37:25),cy,dc?17:25,dc?DARK:GRAY,"Быстрые фразы",()->p.toggle("quick"));
   icon("smile",smileX,cy,24,dc?DIM:GRAY,"Symbol Chat",()->p.toggle("symbols"));
   icon("send",W-(dc?36:23),cy,24,dc?0xb5bac1:BLUE,"Отправить • Enter",p::sendDraft);
   hit(xx-4,bottom,end-xx+8,6,"",()->p.setFocused(p.input),null);
   if(draft.replace("\n"," ↵ ").length()+book.command.length()+t.name.length()+2>255)
     label("1+",W-25,bottom+12,-11,0xe45c54);
 }
 void messages(ThreadData t){
   int yy=bottom-10+p.scroll*2,mid=(left+W)/2;
   boolean filter=!p.query.isBlank()&&!Inbox.contains(t.name,p.query)&&p.mode!=1;
   Shape previous=g.getClip();
   g.clipRect(left+1,bar,W-left-1,bottom-bar);
   int visible=0;
   for(int i=t.messages.size()-1;i>=0;i--){
     Message m=t.messages.get(i);
     if(p.stars&&!m.star||filter&&!Inbox.contains(m.text,p.query))continue;
     visible++;
     String date=Inbox.DATE.format(Instant.ofEpochMilli(m.time));
     boolean day=i==0||!date.equals(Inbox.DATE.format(Instant.ofEpochMilli(t.messages.get(i-1).time)));
     boolean joined=!day&&!filter&&!p.stars&&m.out==t.messages.get(i-1).out&&m.time-t.messages.get(i-1).time<300000;
     String stamp=Inbox.CLOCK.format(Instant.ofEpochMilli(m.time));
     int max=dc?W-left-96:Math.min(490,(W-left)*4/5-22);
     var rows=wrap(filtered(m.text).replace(" ↵ ","\n"),dc?16:15,max,true);
     int meta=width(stamp,12)+(m.out?23:5)+(m.star?17:0);
     int lastWidth=(int)Math.ceil(rows.getLast().line.getAdvance());
     boolean inline=lastWidth+meta+6<=max;
     int w=dc?W-left-1:22+Math.max((int)Math.ceil(rows.stream().mapToDouble(a->a.line.getAdvance()).max().orElse(0)),inline?lastWidth+meta+6:meta);
     int h=dc?rows.size()*21+(joined?0:25):rows.size()*19+15+(inline?0:15);
     int a=dc?left+1:m.out?W-w-15:left+15;
     yy-=h;
     if(yy<bottom&&yy+h>=bar){
       boolean over=y>=bar&&y<bottom&&hit(a,yy,w,h,"",()->{mc().keyboardHandler.setClipboard(m.text);status("Скопировано");},()->{m.star=!m.star;dirty=true;});
       int tx=a+11,base=yy+21;
       if(dc){
         if(over)fill(a,yy,w,h,0,0x2e3035);
         tx=left+71;base=yy+(joined?16:39);
         if(!joined){
           String author=m.out?self():t.name;
           avatar(author,left+16,yy+5,40,false);
           label(author,tx,yy+18,-16,0xf2f3f5);label("Сегодня".equals(dayLabel(date))?"Сегодня, в "+stamp:date+" "+stamp,tx+width(author,-16)+9,yy+18,12,0x949ba4);
         }else if(over)label(stamp,left+15,yy+15,11,DIM);
         if(m.star||m.failed)DesktopIcon.draw(g,m.failed?"close":"star",W-20,yy+13,16,m.failed?0xff6464:0xffc044);
       }else{
         int bg=m.out?0x2b5278:0x182533;
         fill(a,yy+1,w,h,11,0x09121b);fill(a,yy,w,h,11,bg);
         if(i==t.messages.size()-1||t.messages.get(i+1).out!=m.out){
           int q=m.out?a+w:a,dir=m.out?1:-1;
           g.setColor(new Color(bg));g.fillPolygon(new int[]{q-dir*10,q-dir,q+dir*6,q-dir*11},new int[]{yy+h-14,yy+h-9,yy+h,yy+h},4);
         }
         int right=a+w-9,mc=m.out?0x93c4eb:0x87a1b7;
         if(m.out){DesktopIcon.draw(g,m.failed?"close":m.pending?"dots":"check",right-7,yy+h-11,16,m.failed?0xe54d44:mc);right-=19;}
         label(stamp,right-width(stamp,12),yy+h-7,12,mc);
         if(m.star)DesktopIcon.draw(g,"star",right-39,yy+h-12,14,0xe5a529);
       }
       g.setColor(new Color(dc?0xdbdee1:0xf5f5f5));
       for(Row row:rows){row.line.draw(g,tx,base);base+=dc?21:19;}
     }
     yy-=dc?joined?1:13:4;
     if(day){
       yy-=dc?36:40;String label=dayLabel(date);int wid=width(label,-13);
       if(dc){line(left+18,yy+16,mid-wid/2-9,yy+16,0x45474e);line(mid+wid/2+9,yy+16,W-18,yy+16,0x45474e);}
       else {g.setColor(new Color(0xd4213446,true));g.fillRoundRect(mid-wid/2-12,yy+5,wid+24,26,26,26);}
       label(label,mid-wid/2,yy+22,-13,dc?0xb5bac1:WHITE);
     }
     if(yy<bar-15)break;
   }
   if(dc&&visible>0&&yy>bar+136&&!filter&&!p.stars){
     int a=left+18;
     avatar(t.name,a,yy-137,64,false);
     label(t.name,a,yy-44,-27,WHITE);
     label("Это начало вашей личной переписки с "+t.name+".",a,yy-17,14,DIM);
   }
   if(visible==0){String s=p.stars?"Нет избранных":filter?"Нет совпадений":"Начните переписку";fill(mid-95,H/2-16,190,32,16,dc?0x242529:0x294058);label(s,mid-width(s,14)/2,H/2+5,14,WHITE);}
   p.scroll=Math.clamp(p.scroll,0,Math.max(0,p.scroll+(bar+6-yy)/2));
   g.setClip(previous);
   if(p.scroll>0){fill(W-53,bottom-51,38,38,19,dc?0x202225:PANEL);icon("down",W-34,bottom-32,22,GRAY,"К последним",()->p.scroll=0);}
 }
 String dayLabel(String date){return date.equals(Inbox.DATE.format(Instant.now()))?"Сегодня":date;}
}
