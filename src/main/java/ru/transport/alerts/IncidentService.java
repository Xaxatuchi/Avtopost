package ru.transport.alerts;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.sql.*;
import java.time.*;
import java.util.*;

@Service
@Transactional
public class IncidentService {
    private final JdbcTemplate db;
    private final ReportPdf pdf;

    public IncidentService(JdbcTemplate db, ReportPdf pdf) { this.db=db; this.pdf=pdf; }
    static LocalDateTime now() {
        return LocalDateTime.now(ZoneId.of("Europe/Moscow")).withNano(0);
    }
    public record Revision(long changeId, long lastId) {}
    public record Resource(byte[] content, String type, String name) {}
    public record Summary(long id, long busId, EventType type, LocalDateTime timestamp,
                          String location, StatusType status) {}

    @Transactional(readOnly=true)
    public Revision revision() {
        return db.queryForObject("""
            SELECT COALESCE(MAX(id),0), (SELECT COALESCE(MAX(id),0) FROM alerts) FROM journal
            """, (rs,i)->new Revision(rs.getLong(1),rs.getLong(2)));
    }
    @Transactional(readOnly=true)
    public List<User> operators() {
        return db.query("SELECT * FROM operators ORDER BY id",(rs,i)->new User(rs.getLong("id"),rs.getString("full_name")));
    }
    @Transactional(readOnly=true)
    public List<Bus> buses() {
        return db.query("SELECT * FROM buses ORDER BY id",(rs,i)->new Bus(rs.getLong("id"),rs.getString("model")));
    }
    @Transactional(readOnly=true)
    public List<Summary> summaries() {
        return db.query("SELECT id,bus_id,event_type,occurred_at,location,state FROM alerts ORDER BY id DESC",
            (rs,i)->new Summary(rs.getLong(1),rs.getLong(2),EventType.parse(rs.getString(3)),
                rs.getTimestamp(4).toLocalDateTime(),rs.getString(5),StatusType.parse(rs.getString(6))));
    }
    @Transactional(readOnly=true)
    public List<Alert> list(String status) {
        String filter=status==null || status.isBlank() ? null : StatusType.parse(status).code();
        var ids=filter==null ? db.queryForList("SELECT id FROM alerts ORDER BY id DESC",Long.class)
            : db.queryForList("SELECT id FROM alerts WHERE state=? ORDER BY id DESC",Long.class,filter);
        return ids.stream().map(this::get).toList();
    }
    @Transactional(readOnly=true)
    public Alert get(long id) {
        var media=db.query("SELECT id,file_name,mime FROM media WHERE alert_id=? ORDER BY id",
            (rs,i)->new Alert.Media(rs.getLong(1),rs.getString(2),rs.getString(3),
                "/api/incidents/"+id+"/media/"+rs.getLong(1)),id);
        var history=db.query("SELECT created_at,note FROM journal WHERE alert_id=? ORDER BY id",
            (rs,i)->new Alert.History(rs.getTimestamp(1).toLocalDateTime(),rs.getString(2)),id);
        var result=db.query("""
            SELECT a.*, b.model, u.full_name FROM alerts a
            JOIN buses b ON b.id=a.bus_id LEFT JOIN operators u ON u.id=a.operator_id
            WHERE a.id=?
            """,(rs,i)->{
                User user=rs.getObject("operator_id")==null ? null : new User(rs.getLong("operator_id"),rs.getString("full_name"));
                var status=StatusType.parse(rs.getString("state"));
                return new Alert(id, new Bus(rs.getLong("bus_id"),rs.getString("model")),
                    EventType.parse(rs.getString("event_type")),rs.getTimestamp("occurred_at").toLocalDateTime(),
                    rs.getString("location"),rs.getString("description"),status,
                    media.stream().filter(m->!m.video()).map(Alert.Media::url).toList(),user,
                    rs.getString("sensor"),media,history,rs.getString("resolution"),
                    rs.getObject("resolved_at",LocalDateTime.class),
                    status==StatusType.RESOLVED ? "/api/incidents/"+id+"/report.pdf" : null);
            },id);
        if (result.isEmpty()) throw ApiError.missing("Инцидент не найден.");
        return result.get(0);
    }

    private static String text(String value, int limit, String field) {
        String clean=value==null ? "" : value.strip().replaceAll("\\s+"," ");
        if(clean.length()>limit) throw ApiError.bad(field+" — не более "+limit+" символов.");
        return clean;
    }
    public Alert create(Long busId,String type,String source,LocalDateTime timestamp,String location,String description) {
        var kind=EventType.parse(type);
        var sensor=source==null || source.isBlank() ? kind.defaultSource : source;
        if(!Set.of("camera","accelerometer","button").contains(sensor)) throw ApiError.bad("Неизвестный источник сигнала.");
        if(busId==null) throw ApiError.bad("Укажите автобус.");
        if(db.queryForObject("SELECT COUNT(*) FROM buses WHERE id=?",Integer.class,busId)==0)
            throw ApiError.missing("Автобус не найден в справочнике.");
        var address=text(location,180,"Место события");
        if(address.isBlank()) throw ApiError.bad("Укажите место события.");
        var note=text(description,1200,"Описание");
        var when=timestamp==null ? now() : timestamp.withNano(0);
        var key=new GeneratedKeyHolder();
        db.update(con -> {
            var st=con.prepareStatement("""
                INSERT INTO alerts(bus_id,event_type,sensor,occurred_at,location,description,state)
                VALUES(?,?,?,?,?,?,'new')
                """,new String[]{"ID"});
            st.setLong(1,busId); st.setString(2,kind.code()); st.setString(3,sensor);
            st.setObject(4,when); st.setString(5,address); st.setString(6,note);
            return st;
        },key);
        long id=Objects.requireNonNull(key.getKey()).longValue();
        record(id,"Сигнал получен. Инцидент зарегистрирован.");
        return get(id);
    }
    private void record(long id,String event) {
        db.update("INSERT INTO journal(alert_id,created_at,note) VALUES(?,?,?)",id,now(),event);
    }
    // Блокировка одной записи защищает её от одновременного изменения двумя диспетчерами.
    private Alert lock(long id) {
        if(db.queryForList("SELECT id FROM alerts WHERE id=? FOR UPDATE",Long.class,id).isEmpty())
            throw ApiError.missing("Инцидент не найден.");
        return get(id);
    }
    public Alert assign(long id,Long userId) {
        Alert a=lock(id);
        if(a.status()==StatusType.RESOLVED) throw ApiError.conflict("Инцидент уже закрыт.");
        if(userId==null) throw ApiError.bad("Выберите ответственного.");
        User person=operators().stream().filter(u->u.id().equals(userId)).findFirst()
            .orElseThrow(()->ApiError.missing("Сотрудник не найден."));
        if(person.equals(a.assignedTo())) return a;
        db.update("UPDATE alerts SET operator_id=? WHERE id=?",userId,id);
        record(id,"Назначен ответственный — "+person.name()+".");
        return get(id);
    }

    public Alert change(long id,String status,String resolution) {
        Alert a=lock(id);
        var target=StatusType.parse(status);
        if(target==a.status()) return a;
        if(a.status()==StatusType.NEW && target==StatusType.IN_PROGRESS) {
            if(a.assignedTo()==null) throw ApiError.conflict("Сначала назначьте ответственного.");
            db.update("UPDATE alerts SET state='in_progress' WHERE id=?",id);
            record(id,"Ответственный принял инцидент в работу.");
        } else if(a.status()==StatusType.IN_PROGRESS && target==StatusType.RESOLVED) {
            String result=text(resolution,1200,"Результат");
            db.update("UPDATE alerts SET state='resolved',resolved_at=?,resolution=? WHERE id=?",now(),
                result.isBlank() ? "Обработка завершена. Дополнительный комментарий не указан." : result,id);
            record(id,"Инцидент закрыт. Акт сформирован.");
            // Закрытие и сохранение акта проходят в одной транзакции.
            Alert closed=get(id);
            db.update("INSERT INTO reports(alert_id,content) VALUES(?,?)",id,pdf.generate(closed));
            return closed;
        } else throw ApiError.conflict("Допустимый порядок — новый, в работе, закрыт.");
        return get(id);
    }

    public Alert upload(long id,List<MultipartFile> files) {
        var a=lock(id);
        if(a.status()==StatusType.RESOLVED) throw ApiError.conflict("В закрытом инциденте нельзя менять материалы.");
        if(files.isEmpty()) throw ApiError.bad("Выберите фото или видео.");
        if(a.media().size()+files.size()>12) throw ApiError.bad("Для одного инцидента доступно до 12 файлов.");
        for(var file:files) {
            if(file.isEmpty()) throw ApiError.bad("Файл пуст.");
            try {
                byte[] data=file.getBytes();
                String mime=mediaType(data);
                String name=Objects.toString(file.getOriginalFilename(),"Материал").replace('\\','/');
                name=text(name.substring(name.lastIndexOf('/')+1),140,"Имя файла");
                if(name.isBlank()) name="Материал";
                db.update("INSERT INTO media(alert_id,file_name,mime,content) VALUES(?,?,?,?)",id,name,mime,data);
                record(id,"Прикреплено "+(mime.startsWith("image")?"фото":"видео")+" — "+name);
            } catch(IOException ex) { throw ApiError.bad("Не удалось прочитать вложение."); }
        }
        return get(id);
    }

    private static String mediaType(byte[] b) {
        if(b.length>=12) {
            if(b[0]==(byte)0xFF && b[1]==(byte)0xD8 && b[2]==(byte)0xFF) return "image/jpeg";
            if(Arrays.equals(b,0,8,new byte[]{(byte)137,80,78,71,13,10,26,10},0,8)) return "image/png";
            if(b[4]=='f' && b[5]=='t' && b[6]=='y' && b[7]=='p') return "video/mp4";
            if(b[0]==26 && b[1]==69 && b[2]==(byte)223 && b[3]==(byte)163) return "video/webm";
        }
        throw ApiError.bad("Выберите файл JPEG, PNG, MP4 или WebM.");
    }
    @Transactional(readOnly=true)
    public Resource media(long id,long fileId) {
        var rows=db.query("SELECT content,mime,file_name FROM media WHERE alert_id=? AND id=?",
            (rs,i)->new Resource(rs.getBytes(1),rs.getString(2),rs.getString(3)),id,fileId);
        if(rows.isEmpty()) throw ApiError.missing("Вложение не найдено.");
        return rows.get(0);
    }
    @Transactional(readOnly=true)
    public byte[] report(long id) {
        if(get(id).status()!=StatusType.RESOLVED) throw ApiError.conflict("Акт будет доступен после закрытия.");
        return db.queryForObject("SELECT content FROM reports WHERE alert_id=?",byte[].class,id);
    }
}
