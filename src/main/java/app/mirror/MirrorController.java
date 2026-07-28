package app.mirror;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Captura qualquer requisicao HTTP (qualquer metodo/caminho), loga de forma
 * organizada headers e body com seus respectivos tamanhos, e devolve o mesmo
 * conteudo como eco em JSON.
 */
@RestController
public class MirrorController {

    private static final Logger log = LoggerFactory.getLogger(MirrorController.class);

    @RequestMapping(value = "/**")
    public ResponseEntity<Map<String, Object>> mirror(HttpServletRequest request,
            @RequestBody(required = false) byte[] body) {

        List<Map<String, String>> headers = new ArrayList<>();
        long headersSizeBytes = 0;

        Enumeration<String> headerNames = request.getHeaderNames();
        if (headerNames != null) {
            while (headerNames.hasMoreElements()) {
                String name = headerNames.nextElement();
                Enumeration<String> values = request.getHeaders(name);
                while (values.hasMoreElements()) {
                    String value = values.nextElement();
                    headers.add(Map.of("name", name, "value", value));
                    headersSizeBytes += (name + ": " + value + "\r\n").getBytes(StandardCharsets.UTF_8).length;
                }
            }
        }

        int bodySizeBytes = body != null ? body.length : 0;
        boolean bodyIsUtf8Text = true;
        String bodyText = "";
        if (bodySizeBytes > 0) {
            String decoded = decodeStrictUtf8(body);
            if (decoded != null) {
                bodyText = decoded;
            } else {
                bodyText = Base64.getEncoder().encodeToString(body);
                bodyIsUtf8Text = false;
            }
        }

        String queryString = request.getQueryString();

        logRequest(request, headers, headersSizeBytes, bodySizeBytes, bodyText, bodyIsUtf8Text, queryString);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("receivedAt", Instant.now().toString());
        response.put("method", request.getMethod());
        response.put("path", request.getRequestURI());
        response.put("query", queryString);
        response.put("remoteAddr", request.getRemoteAddr());
        response.put("protocol", request.getProtocol());
        response.put("headersCount", headers.size());
        response.put("headersSizeBytes", headersSizeBytes);
        response.put("headers", headers);
        response.put("bodySizeBytes", bodySizeBytes);
        response.put("bodyEncoding", bodyIsUtf8Text ? "utf-8" : "base64");
        response.put("body", bodyText);

        return ResponseEntity.ok(response);
    }

    private void logRequest(HttpServletRequest request, List<Map<String, String>> headers, long headersSizeBytes,
            int bodySizeBytes, String bodyText, boolean bodyIsUtf8Text, String queryString) {

        StringBuilder sb = new StringBuilder();
        sb.append(System.lineSeparator());
        sb.append("=".repeat(80)).append(System.lineSeparator());
        sb.append("[MIRROR] Requisicao recebida em ").append(Instant.now()).append(System.lineSeparator());
        sb.append("-".repeat(80)).append(System.lineSeparator());
        sb.append(String.format("%-14s: %s%n", "Metodo", request.getMethod()));
        sb.append(String.format("%-14s: %s%n", "Path", request.getRequestURI()));
        sb.append(String.format("%-14s: %s%n", "Query", queryString == null ? "-" : queryString));
        sb.append(String.format("%-14s: %s%n", "Remote Addr", request.getRemoteAddr()));
        sb.append(String.format("%-14s: %s%n", "Protocolo", request.getProtocol()));
        sb.append("-".repeat(80)).append(System.lineSeparator());
        sb.append(String.format("Headers (%d, %d bytes):%n", headers.size(), headersSizeBytes));
        for (Map<String, String> h : headers) {
            sb.append(String.format("  %-30s: %s%n", h.get("name"), h.get("value")));
        }
        sb.append("-".repeat(80)).append(System.lineSeparator());
        sb.append(String.format("Body (%d bytes%s):%n", bodySizeBytes, bodyIsUtf8Text ? "" : ", base64"));
        if (!bodyText.isEmpty()) {
            sb.append(bodyText).append(System.lineSeparator());
        }
        sb.append("=".repeat(80));

        log.info(sb.toString());
    }

    private String decodeStrictUtf8(byte[] bytes) {
        try {
            CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT);
            return decoder.decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }
}
