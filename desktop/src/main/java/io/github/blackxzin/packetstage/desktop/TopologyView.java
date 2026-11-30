package io.github.blackxzin.packetstage.desktop;

import javafx.geometry.Point2D;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Objects;

final class TopologyView extends Region {
    record Device(String id, String name, String type, double x, double y, boolean available) {}
    record Edge(String from, String to, long latency) {}
    record Packet(String from, String to, double progress) {}
    interface Actions {
        void select(String id);
        void move(String id, double x, double y);
    }

    private static final double BOX_WIDTH = 114, BOX_HEIGHT = 50, MARGIN = 16;

    private final Canvas canvas = new Canvas();
    private final Actions actions;
    private final Map<String, Device> deviceIndex = new HashMap<>();
    private List<Device> devices = List.of();
    private List<Edge> edges = List.of();
    private List<Packet> packets = List.of();
    private String source, target, selected;
    private Device grabbed;
    private Point2D press, drag;
    private double minX, minY, scale = 1, offsetX, offsetY;

    TopologyView(Actions actions) {
        this.actions = actions;
        getChildren().add(canvas);
        setMinSize(200, 160);
        canvas.setOnMousePressed(e -> {
            press = new Point2D(e.getX(), e.getY());
            grabbed = devices.reversed().stream().filter(d -> {
                Point2D p = point(d);
                return Math.abs(p.getX()-press.getX()) <= halfBoxWidth() && Math.abs(p.getY()-press.getY()) <= halfBoxHeight();
            }).findFirst().orElse(null);
        });
        canvas.setOnMouseDragged(e -> {
            if (grabbed != null && press.distance(e.getX(), e.getY()) > 3) {
                double hw = halfBoxWidth()+1, hh = halfBoxHeight()+1;
                double x = Math.clamp(e.getX(), hw, Math.max(hw, getWidth()-hw));
                double y = Math.clamp(e.getY(), hh, Math.max(hh, getHeight()-hh));
                drag = new Point2D(x, y).subtract(press);
                paint();
            }
        });
        canvas.setOnMouseReleased(e -> {
            Device d = grabbed;
            Point2D delta = drag;
            grabbed = null;
            drag = null;
            if (d == null) return;
            if (delta == null) actions.select(d.id());
            else actions.move(d.id(), d.x()+delta.getX()/scale, d.y()+delta.getY()/scale);
            paint();
        });
    }

    void topology(List<Device> devices, List<Edge> edges, boolean refit) {
        this.devices = List.copyOf(devices);
        this.edges = List.copyOf(edges);
        deviceIndex.clear();
        devices.forEach(d -> deviceIndex.put(d.id(), d));
        if (refit) fit();
        paint();
    }

    void mark(String selected, String source, String target, List<Packet> packets) {
        this.selected = selected;
        this.source = source;
        this.target = target;
        this.packets = packets;
        paint();
    }

    @Override protected void layoutChildren() {
        canvas.setWidth(getWidth());
        canvas.setHeight(getHeight());
        fit();
        paint();
    }

    private void fit() {
        if (devices.isEmpty()) return;
        minX = devices.stream().mapToDouble(Device::x).min().orElse(0);
        minY = devices.stream().mapToDouble(Device::y).min().orElse(0);
        double rangeX = devices.stream().mapToDouble(Device::x).max().orElse(0)-minX;
        double rangeY = devices.stream().mapToDouble(Device::y).max().orElse(0)-minY;
        double topologyWidth = Math.max(1,rangeX)+BOX_WIDTH+2*MARGIN;
        double topologyHeight = Math.max(1,rangeY)+BOX_HEIGHT+2*MARGIN;
        scale = Math.min(1, Math.min(getWidth()/topologyWidth, getHeight()/topologyHeight));
        offsetX = (getWidth()-rangeX*scale)/2;
        offsetY = (getHeight()-rangeY*scale)/2;
    }

    private double halfBoxWidth() { return BOX_WIDTH*scale/2; }
    private double halfBoxHeight() { return BOX_HEIGHT*scale/2; }

    private Point2D point(Device d) {
        Point2D p = new Point2D(offsetX+(d.x()-minX)*scale, offsetY+(d.y()-minY)*scale);
        return d == grabbed && drag != null ? p.add(drag) : p;
    }

    private Device byId(String id) {
        return deviceIndex.get(id);
    }

    // Keep each directed lane on its own side of the center line.
    private Point2D[] lane(String from, String to) {
        Device a = byId(from), b = byId(to);
        if (a == null || b == null) return null;
        Point2D start = point(a), end = point(b);
        Point2D u = end.subtract(start).normalize();
        if (u.magnitude() == 0) return null;
        Point2D offset = new Point2D(-u.getY(),u.getX()).multiply(7*scale);
        double trim = Math.min(start.distance(end)*0.4,
            Math.min((halfBoxWidth()+2)/Math.max(0.001,Math.abs(u.getX())),
                     (halfBoxHeight()+2)/Math.max(0.001,Math.abs(u.getY()))));
        return new Point2D[]{start.add(offset).add(u.multiply(trim)),end.add(offset).subtract(u.multiply(trim))};
    }

    private void paint() {
        GraphicsContext g = canvas.getGraphicsContext2D();
        double w = canvas.getWidth(), h = canvas.getHeight();
        g.setFill(Color.web("#111e2b"));
        g.fillRect(0,0,w,h);
        g.setFill(Color.web("#314253"));
        for (int x=12;x<w;x+=24) for (int y=12;y<h;y+=24) g.fillOval(x,y,1.5,1.5);
        g.setTextAlign(TextAlignment.CENTER);
        for (Edge edge : edges) {
            Point2D[] ends = lane(edge.from(),edge.to());
            if (ends == null) continue;
            Point2D a = ends[0], b = ends[1], u = b.subtract(a).normalize();
            g.setStroke(Color.web("#7294a5"));
            g.setLineWidth(1.5);
            g.strokeLine(a.getX(),a.getY(),b.getX(),b.getY());
            Point2D base = b.subtract(u.multiply(9*scale)), side = new Point2D(-u.getY(),u.getX()).multiply(4*scale);
            g.setFill(Color.web("#9ab9c5"));
            g.fillPolygon(new double[]{b.getX(),base.getX()+side.getX(),base.getX()-side.getX()},
                          new double[]{b.getY(),base.getY()+side.getY(),base.getY()-side.getY()},3);
        }
        double boxW = BOX_WIDTH*scale, boxH = BOX_HEIGHT*scale;
        double nameFont = Math.max(10,13*scale), typeFont = Math.max(9,11*scale);
        for (Device d : devices) {
            Point2D p = point(d);
            double x=p.getX(), y=p.getY();
            boolean active = Objects.equals(d.id(),source) || Objects.equals(d.id(),target);
            g.setFill(Color.web(active ? "#194d51" : "#203345"));
            g.fillRoundRect(x-boxW/2,y-boxH/2,boxW,boxH,12*scale,12*scale);
            g.setStroke(Color.web(active ? "#60e2cc" : d.id().equals(selected) ? "#f6c975" : "#536c7e"));
            g.setLineWidth(active || d.id().equals(selected) ? 2.5 : 1);
            g.strokeRoundRect(x-boxW/2,y-boxH/2,boxW,boxH,12*scale,12*scale);
            g.setFill(Color.WHITE);
            g.setFont(Font.font("System",FontWeight.BOLD,nameFont));
            g.fillText(d.name(),x,y-2*scale,boxW-9);
            g.setFont(Font.font(typeFont));
            g.setFill(Color.web(d.available() ? "#c1d1d9" : "#ffce88"));
            g.fillText(d.type()+(d.available() ? "" : " · offline"),x,y+15*scale,boxW-9);
        }
        for (Packet packet : packets) {
            Point2D[] ends = lane(packet.from(),packet.to());
            if (ends == null) continue;
            Point2D p = ends[0].add(ends[1].subtract(ends[0]).multiply(packet.progress()));
            double r = Math.max(3,5*scale);
            g.setFill(Color.web("#ffd379"));
            g.fillOval(p.getX()-r,p.getY()-r,r*2,r*2);
        }
    }
}
