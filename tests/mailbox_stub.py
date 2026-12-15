import socketserver, threading, re
class Mail(socketserver.StreamRequestHandler):
    def handle(self):
        self.wfile.write(b"220 localhost\r\n")
        for line in self.rfile:
            reply = b"250 OK"
            if line.startswith(b"DATA"):
                self.wfile.write(b"354 Send\r\n")
                msg = b"".join(iter(self.rfile.readline,b".\r\n"))
                self.server.code = re.findall(rb"[a-f0-9-]{36}",msg)[-1].decode()
            if line.startswith(b"QUIT"):
                self.wfile.write(b"221 Bye\r\n")
                return
            self.wfile.write(reply+b"\r\n")

mail=socketserver.TCPServer(("127.0.0.1",1025),Mail)
threading.Thread(target=mail.serve_forever,daemon=True).start()

