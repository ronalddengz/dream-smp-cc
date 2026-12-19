package fogchess.net;

import org.apache.xmlrpc.XmlRpcException;
import org.apache.xmlrpc.server.PropertyHandlerMapping;
import org.apache.xmlrpc.server.RequestProcessorFactoryFactory;
import org.apache.xmlrpc.server.XmlRpcServerConfigImpl;
import org.apache.xmlrpc.webserver.WebServer;

import java.io.IOException;

/** Embedded Apache XML-RPC server configured to run one request computation at a time. */
final class XmlRpcServer implements AutoCloseable {
    private final PeerRpcHandler handler;
    private WebServer webServer;

    /** Creates a server wrapper for one peer's request handler. */
    XmlRpcServer(PeerRpcHandler handler) {
        this.handler = handler;
    }

    /** Binds the RPC handler to the requested local port and starts listening. */
    void start(int port) throws IOException, XmlRpcException {
        webServer = new WebServer(port);
        org.apache.xmlrpc.server.XmlRpcServer rpcServer = webServer.getXmlRpcServer();
        rpcServer.setMaxThreads(1);

        XmlRpcServerConfigImpl config = new XmlRpcServerConfigImpl();
        config.setKeepAliveEnabled(false);
        rpcServer.setConfig(config);

        PropertyHandlerMapping handlers = new PropertyHandlerMapping();
        handlers.setRequestProcessorFactoryFactory(new RequestProcessorFactoryFactory() {
            /** Reuses the single handler while the server serializes computations. */
            @Override
            public RequestProcessorFactory getRequestProcessorFactory(Class handlerClass) {
                return request -> handler;
            }
        });
        handlers.addHandler("peer", PeerRpcHandler.class);
        rpcServer.setHandlerMapping(handlers);
        webServer.start();
    }

    /** Stops the listener if it has been started. */
    @Override
    public void close() {
        if (webServer != null) webServer.shutdown();
    }
}
