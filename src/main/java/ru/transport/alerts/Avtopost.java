package ru.transport.alerts;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.boot.CommandLineRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import java.time.*;
import java.util.Locale;

@SpringBootApplication
public class Avtopost {
    public static void main(String[] args) {
        var ctx = (ServletWebServerApplicationContext) SpringApplication.run(Avtopost.class,args);
        String url="http://127.0.0.1:"+ctx.getWebServer().getPort()+"/";
        System.out.println("\nАВТОПОСТ   |   "+url+"\nДля завершения нажмите Ctrl+C.\n");
        if (ctx.getEnvironment().getProperty("app.open-browser",Boolean.class,false)
                && System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows")) {
            try { new ProcessBuilder("rundll32.exe","url.dll,FileProtocolHandler",url).start(); }
            catch (Exception e) { System.out.println("Откройте в браузере "+url); }
        }
    }

    /** Примеры создаются только при первом запуске на пустой базе. */
    @Bean CommandLineRunner examples(IncidentService service, @Value("${app.demo:true}") boolean demo) {
        return args -> {
            if (!demo || service.revision().lastId()!=0) return;
            var t=IncidentService.now();
            var old=service.create(104L,"hard_braking",null,t.minusMinutes(48),
                    "Проспект Мира, 24","Акселерометр зафиксировал резкое снижение скорости.");
            service.assign(old.id(),2L);
            service.change(old.id(),"in_progress",null);
            service.change(old.id(),"resolved","Диспетчер связался с водителем. Водитель подтвердил штатное торможение перед препятствием.");
            var work=service.create(102L,"passenger_fall",null,t.minusMinutes(21),
                    "Остановка «Медгородок»","Камера зафиксировала падение пассажира у средней двери.");
            service.assign(work.id(),3L);
            service.change(work.id(),"in_progress",null);
            service.create(105L,"button",null,t.minusMinutes(8),
                    "Проспект Чулман, 12","В салоне нажата кнопка экстренного вызова. Требуется связь с водителем.");
            service.create(101L,"accident","accelerometer",t.minusMinutes(2),
                    "Проспект Московский, 37","Датчик зарегистрировал удар и остановку автобуса. Необходимо уточнить обстоятельства у водителя.");
        };
    }
}
