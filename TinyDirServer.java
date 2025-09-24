import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.Comparator;

public class TinyDirServer {

    // quando requisitado conteúdo com final em ".jpg" alterar o Content-Type do navegador para "image/jpg"
    private static String getContentType(Path filePath) {
    String fileName = filePath.getFileName().toString().toLowerCase();
    
    if (fileName.endsWith(".html") || fileName.endsWith(".htm")) {
        return "text/html; charset=utf-8";
    } else if (fileName.endsWith(".jpg")){
        return "image/jpg";
    } else {
    return "application/octet-stream"; // content type genérico
    }
}
    public static void main(String[] args) throws Exception {
        Path ROOT_DIR = Paths.get(args[0]);
        ROOT_DIR = ROOT_DIR.toAbsolutePath().normalize();
        if (!Files.isDirectory(ROOT_DIR)) {
            System.err.println("ROOT_DIR is not a directory: " + ROOT_DIR);
            return;
        }

        System.out.println("Serving plain listing of " + ROOT_DIR + " on http://localhost:8080/");
        try (ServerSocket server = new ServerSocket(8080)) {
            while (true) {
                String requestedFile = "";
                try (Socket sock = server.accept()) {
                    sock.setSoTimeout(5000);
                    
                    // requisição
                    InputStream in = sock.getInputStream();
                    StringBuilder requestBuilder = new StringBuilder();
                    byte[] buffer = new byte[1024];
                    int bytesRead;
                    
                    while ((bytesRead = in.read(buffer)) != -1) {
                        requestBuilder.append(new String(buffer, 0, bytesRead, StandardCharsets.US_ASCII));
                        if (requestBuilder.toString().contains("\r\n\r\n")) {
                            break;
                        }
                    }
                    
                    String request = requestBuilder.toString();
                    String[] requestLines = request.split("\r\n");
                    
                    if (requestLines.length > 0 && requestLines[0].startsWith("GET")) {
                        String[] parts = requestLines[0].split(" ");
                        if (parts.length > 1) {
                            String path = parts[1];
                            if (path.equals("/")) {
                                requestedFile = "";
                            } else if (path.startsWith("/")) {
                                requestedFile = path.substring(1);
                            } else {
                                requestedFile = path;
                            }
                        }
                    }
                    
                    // serviço html
                    if (!requestedFile.isEmpty() && Files.exists(ROOT_DIR.resolve(requestedFile))) {
                        Path filePath = ROOT_DIR.resolve(requestedFile).normalize();
                        
                    System.out.println("Requested file: '" + requestedFile + "'");

                        // Verificação de segurança
                        if (filePath.startsWith(ROOT_DIR) && Files.isRegularFile(filePath)) {
                            try {
                                byte[] fileContent = Files.readAllBytes(filePath);
                                
                                String contentType = getContentType(filePath);
                                
                                String headers = "HTTP/1.1 200 OK\r\n" +
                                               "Content-Type: "+ contentType +"\r\n" +
                                               "Content-Length: " + fileContent.length + "\r\n" +
                                               "Connection: close\r\n\r\n";

                                OutputStream out = sock.getOutputStream();
                                out.write(headers.getBytes(StandardCharsets.US_ASCII));
                                out.write(fileContent);
                                out.flush();
                                continue;
                            } catch (Exception e) {
                                System.err.println("Error serving file: " + e.getMessage());
                            }
                        }
                    }

                    // listagem do diretório
                    StringBuilder bodySb = new StringBuilder();
                    bodySb.append("<html><head><title>Directory Listing</title></head><body>");
                    bodySb.append("<h1>Listing of ").append(ROOT_DIR).append("</h1>");
                    bodySb.append("<pre>");
                    
                    try (var stream = Files.list(ROOT_DIR).sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase()))) {
                        stream.forEach(p -> {
                            boolean isDir = Files.isDirectory(p);
                            String fileName = p.getFileName().toString();
                            boolean isHtmlFile = !isDir && fileName.toLowerCase().endsWith(".html");
                            
                            bodySb.append(isDir ? "[DIR]  " : "[FILE] ");

                            if (isHtmlFile) {
                                bodySb.append(String.format("<a href='%s'>", fileName));
                            }

                            bodySb.append(fileName);

                            if (isHtmlFile) {
                                bodySb.append("</a>");
                            }

                            bodySb.append(isDir ? "/" : "").append("\n");
                        });
                    }
                    
                    bodySb.append("</pre>");
                    bodySb.append("<p>Requested resource: ").append(requestedFile).append("</p>");
                    bodySb.append("</body></html>");

                    byte[] body = bodySb.toString().getBytes(StandardCharsets.UTF_8);
                    String headers = "HTTP/1.1 200 OK\r\n" +
                                   "Content-Type: text/html; charset=utf-8\r\n" +
                                   "Content-Length: " + body.length + "\r\n" +
                                   "Connection: close\r\n\r\n";

                    OutputStream out = sock.getOutputStream();
                    out.write(headers.getBytes(StandardCharsets.US_ASCII));
                    out.write(body);
                    out.flush();
                    
                } catch (Exception ex) {
                    System.err.println("Error handling request: " + ex.getMessage());
                    ex.printStackTrace();
                }
            }
        }
    }
}