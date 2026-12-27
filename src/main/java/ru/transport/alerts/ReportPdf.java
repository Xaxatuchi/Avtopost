package ru.transport.alerts;

import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.*;
import org.springframework.stereotype.Component;
import java.io.*;
import java.util.*;
import java.time.format.DateTimeFormatter;
import java.awt.Color;

@Component
public class ReportPdf {
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd.MM.yyyy  HH:mm:ss");
    private static final Color NAVY=new Color(23,43,71), BLUE=new Color(23,83,182),
        MUTED=new Color(78,100,124), TEAL=new Color(6,111,91), PALE=new Color(235,243,252);

    public byte[] generate(Alert alert) {
        try(var doc=new PDDocument();var out=new ByteArrayOutputStream()) {
            doc.getDocumentInformation().setTitle("Акт об инциденте № "+alert.id());
            var page=new Layout(doc,alert);
            page.render();
            doc.save(out);
            return out.toByteArray();
        } catch(IOException ex) { throw new UncheckedIOException("Не удалось создать акт",ex); }
    }
    private static class Layout {
        final PDDocument doc;
        final Alert a;
        final PDType0Font regular,bold;
        PDPageContentStream stream;
        float y;
        Layout(PDDocument doc,Alert a) throws IOException {
            this.doc=doc; this.a=a;
            regular=font("Regular"); bold=font("Bold");
        }
        PDType0Font font(String weight) throws IOException {
            try(var in=ReportPdf.class.getResourceAsStream("/fonts/LiberationSans-"+weight+".ttf")) {
                return PDType0Font.load(doc,Objects.requireNonNull(in));
            }
        }
        String safe(String value,PDType0Font font) {
            var s=new StringBuilder();
            value.codePoints().forEach(cp->{
                if(cp<32 || cp>0xffff) { s.append('?');return; }
                try {
                    font.encode(String.valueOf((char)cp));
                    s.append((char)cp);
                } catch(IOException | IllegalArgumentException ex) {s.append('?');}
            });
            return s.toString();
        }
        void text(float x,float baseline,String value,float sz,boolean heavy,Color color) throws IOException {
            var f=heavy?bold:regular;
            stream.beginText();stream.setFont(f,sz);stream.setNonStrokingColor(color);
            stream.newLineAtOffset(x,842-baseline);stream.showText(safe(value,f));stream.endText();
        }
        void rect(float x,float top,float w,float h,Color color) throws IOException {
            stream.setNonStrokingColor(color);stream.addRect(x,842-top-h,w,h);stream.fill();
        }
        void page() throws IOException {
            if(stream!=null)stream.close();
            PDPage page=new PDPage(PDRectangle.A4);doc.addPage(page);
            stream=new PDPageContentStream(doc,page);
            rect(41,32,5,21,BLUE);
            text(55,49,"АВТОПОСТ",15,true,NAVY);
            text(343,47,"УЧЕБНЫЙ ОБРАЗЕЦ     /     АКТ № "+a.id(),9,true,BLUE);
            rect(41,67,513,1,NAVY);
            rect(41,785,513,1,PALE);
            text(41,803,"Диспетчерская служба  /  Время московское  /  Инцидент № "+a.id(),9,false,MUTED);
            text(509,803,"Стр. "+doc.getNumberOfPages(),9,true,NAVY);
            y=92;
        }
        void space(float h) throws IOException {if(y+h>770)page();}
        void heading(String title) throws IOException {
            space(54); y+=11;text(41,y,title,13,true,BLUE);y+=10;
            rect(41,y,513,1,PALE); y+=19;
        }
        void row(String label,String value) throws IOException {
            space(24);
            text(41,y,label,10,false,MUTED);
            String words=safe(value==null || value.isBlank()?"—":value,regular).trim();
            float size=10.6f;
            while(!words.isEmpty()) {
                int pos=0,split=0;
                float width=0;
                while(pos<words.length()) {
                    String c=words.substring(pos,pos+1);
                    width+=regular.getStringWidth(c)*size/1000f;
                    if(width>355)break;
                    if(c.equals(" "))split=pos;
                    pos++;
                }
                if(pos<words.length() && split>0)pos=split;
                pos=Math.max(1,pos);
                space(14);
                text(191,y,words.substring(0,pos),size,false,NAVY);
                words=words.substring(pos).stripLeading();
                y+=14;
            }
            y+=7;
        }
        void render() throws IOException {
            page();
            text(41,106,"Акт об инциденте № "+a.id(),22,true,NAVY);
            text(478,104,"ЗАКРЫТ",11,true,TEAL);
            rect(41,125,513,45,PALE);
            text(52,153,a.type().label,14,true,NAVY);
            text(330,152,"Автобус № "+a.bus().id()+"   /   "+a.bus().model(),11,true,BLUE);
            y=188;
            heading("Обстоятельства");
            row("Дата и время события",DATE.format(a.timestamp()));
            row("Место",a.location());
            row("Источник сигнала",a.sensorName());
            row("Описание",a.description());
            heading("Результат обработки");
            row("Ответственный",a.assignedTo().name());
            row("Закрыт",DATE.format(a.resolvedAt()));
            row("Итог",a.resolution());
            heading("Приложенные материалы");
            if(a.media().isEmpty())row("Вложения","Материалы не прикреплялись.");
            for(var m:a.media())row(m.video()?"Видео":"Фото",m.name());
            heading("Журнал действий");
            for(var event:a.history())row(DATE.format(event.timestamp()),event.text());
            stream.close();
        }
    }
}
