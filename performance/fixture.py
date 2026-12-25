from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from opentelemetry import propagate, trace
from opentelemetry.exporter.otlp.proto.http.trace_exporter import OTLPSpanExporter
from opentelemetry.sdk.resources import Resource
from opentelemetry.sdk.trace import TracerProvider
from opentelemetry.sdk.trace.export import BatchSpanProcessor

provider = TracerProvider(resource=Resource.create({"service.name": "review-fixture"}))
provider.add_span_processor(BatchSpanProcessor(OTLPSpanExporter()))
tracer = provider.get_tracer("fixture")
page = Path(__file__).with_name("reviews.html").read_bytes()


class Fixture(BaseHTTPRequestHandler):
    def do_GET(self):
        context = propagate.extract(dict((k.lower(), v) for k, v in self.headers.items()))
        with tracer.start_as_current_span("GET " + self.path, context=context,
                                          kind=trace.SpanKind.SERVER) as span:
            if self.path not in ("/reviews.html", "/empty"):
                span.set_status(trace.StatusCode.ERROR)
                self.send_error(404)
                return
            body = page if self.path == "/reviews.html" else b"<html></html>"
            self.send_response(200)
            self.send_header("Content-Type", "text/html")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)


if __name__ == "__main__":
    ThreadingHTTPServer.request_queue_size = 128
    ThreadingHTTPServer(("127.0.0.1", 18673), Fixture).serve_forever()
