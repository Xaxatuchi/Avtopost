package ru.transport.alerts;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties={"spring.datasource.url=jdbc:h2:mem:tests;DB_CLOSE_DELAY=-1","app.demo=false","app.open-browser=false"})
class IncidentApiTest {
    @LocalServerPort int port;
    final HttpClient client=HttpClient.newHttpClient();
    final ObjectMapper json=new ObjectMapper();
    String base(){return "http://127.0.0.1:"+port+"/api/incidents";}

    byte[] request(String method,String path,String body,int expected) throws Exception {
        var req=HttpRequest.newBuilder(URI.create(base()+path)).header("Content-Type","application/json")
            .method(method,body==null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body)).build();
        var res=client.send(req,HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(expected,res.statusCode(),()->path+" "+new String(res.body(),StandardCharsets.UTF_8));
        return res.body();
    }
    String create() throws Exception {
        var a=json.readTree(request("POST","","""
            {"busId":101,"type":"hard_braking","location":"Остановка Центр","description":"Сигнал датчика"}
            """,201));
        assertEquals("new",a.path("status").asText());
        assertEquals("accelerometer",a.path("source").asText());
        assertTrue(a.get("assignedTo").isNull());
        return "/"+a.get("id").asLong();
    }
    @Test void fullCycleAndReport() throws Exception {
        String path=create();
        var found=json.readTree(request("GET","?status=new",null,200));
        assertTrue(found.isArray() && found.size()>0);
        request("GET",path+"/report.pdf",null,409);
        request("PUT",path+"/status_change","{\"status\":\"in_progress\"}",409);
        request("PUT",path+"/assign","{\"userId\":1}",200);
        request("PUT",path+"/status_change","{\"status\":\"resolved\"}",409);
        request("PUT",path+"/status_change","{\"status\":\"in_progress\"}",200);
        String close="{\"status\":\"resolved\",\"resolution\":\"Диспетчер связался с водителем.\"}";
        var end=json.readTree(request("PUT",path+"/status_change",close,200));
        assertEquals("resolved",end.get("status").asText());
        assertEquals(4,end.get("history").size());
        byte[] pdf=request("GET",path+"/report.pdf",null,200);
        try(var file=Loader.loadPDF(pdf)) {
            var text=new PDFTextStripper().getText(file);
            assertTrue(text.contains("Хатмуллин") && text.contains("Диспетчер связался"));
        }
        request("PUT",path+"/status_change",close,200);
        assertArrayEquals(pdf,request("GET",path+"/report.pdf",null,200));
        request("PUT",path+"/assign","{\"userId\":2}",409);
    }
    @Test void photoAndFileReadback() throws Exception {
        String path=create();
        byte[] png=Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=");
        var body=HttpRequest.BodyPublishers.concat(
            HttpRequest.BodyPublishers.ofString("--test123\r\nContent-Disposition: form-data; name=\"file\"; filename=\"photo.png\"\r\nContent-Type: image/png\r\n\r\n"),
            HttpRequest.BodyPublishers.ofByteArray(png),HttpRequest.BodyPublishers.ofString("\r\n--test123--\r\n"));
        var req=HttpRequest.newBuilder(URI.create(base()+path+"/photos"))
            .header("Content-Type","multipart/form-data; boundary=test123").POST(body).build();
        var res=client.send(req,HttpResponse.BodyHandlers.ofString());
        assertEquals(200,res.statusCode());
        var url=json.readTree(res.body()).get("photoUrls").get(0).asText();
        assertArrayEquals(png,request("GET",url.substring("/api/incidents".length()),null,200));
    }
    @Test void invalidDataAndMissingRecords() throws Exception {
        request("POST","","{\"busId\":999,\"type\":\"button\",\"location\":\"Тест\"}",404);
        request("GET","/999999",null,404);
        request("GET","?status=other",null,400);
        request("POST","","{\"busId\":101,\"type\":\"accident\",\"location\":\"   \"}",400);
        request("POST","","{\"bus\":{\"id\":101},\"type\":\"passenger_fall\",\"location\":\"Зал\"}",201);
    }
}
