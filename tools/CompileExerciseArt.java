// JDK 21. Render the pinned Open Exercise Art SVG subset at packaging time.
// No SVG parsing, network access or third-party renderer is needed in the app.
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.image.*;
import java.io.*;
import java.nio.file.*;
import java.util.regex.*;
import javax.imageio.ImageIO;

class CompileExerciseArt {
    static final int SIZE=208;
    static final Pattern DIMENSIONS=Pattern.compile("viewBox=\"0 0 (\\d+) (\\d+)\"");
    static final Pattern PATH=Pattern.compile(" d=\"([MLCZ0-9 ,.-]+)\"");
    static final Pattern TOKEN=Pattern.compile("[MLCZ]|-?[0-9]+(?:\\.[0-9]+)?");
    static double number(Matcher tokens) {
        if(!tokens.find()) throw new IllegalArgumentException("Incomplete path");
        return Double.parseDouble(tokens.group());
    }
    static Path2D path(String instructions) {
        var p=new Path2D.Double(Path2D.WIND_EVEN_ODD);
        var t=TOKEN.matcher(instructions);
        while(t.find()) {
            switch(t.group()) {
                case "M" -> p.moveTo(number(t),number(t));
                case "L" -> p.lineTo(number(t),number(t));
                case "C" -> p.curveTo(number(t),number(t),number(t),number(t),number(t),number(t));
                case "Z" -> p.closePath();
                default -> throw new IllegalArgumentException(t.group());
            }
        }
        return p;
    }
    static void render(String svg,File destination) throws Exception {
        var dims=DIMENSIONS.matcher(svg);
        var d=PATH.matcher(svg);
        if(!dims.find() || !d.find() || !svg.contains("transform=\"translate(0 0)\"")
                || !svg.contains("fill-rule=\"evenodd\"")) throw new IOException("Unexpected SVG "+destination);
        int w=Integer.parseInt(dims.group(1)),h=Integer.parseInt(dims.group(2));
        double scale=(double)SIZE/Math.max(w,h);
        int width=(int)Math.ceil(w*scale), height=(int)Math.ceil(h*scale);
        var mask=new BufferedImage(width,height,BufferedImage.TYPE_BYTE_GRAY);
        var g=mask.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(scale,scale);
        g.setColor(Color.WHITE);
        g.fill(path(d.group(1)));
        g.dispose();
        if(d.find()) throw new IOException("Multiple paths");
        save(mask,destination);
    }
    static void save(BufferedImage mask, File destination) throws IOException {
        int width=mask.getWidth(), height=mask.getHeight();
        // Store antialiasing as alpha. The theme supplies the foreground colour.
        byte[] ink=new byte[16],alpha=new byte[16];
        for(int i=0;i<16;i++) { ink[i]=alpha[i]=(byte)(i*17); }
        var palette=new IndexColorModel(4,16,ink,ink,ink,alpha);
        var icon=new BufferedImage(width,height,BufferedImage.TYPE_BYTE_BINARY,palette);
        for(int y=0;y<height;y++) for(int x=0;x<width;x++)
            icon.getRaster().setSample(x,y,0,(mask.getRaster().getSample(x,y,0)+8)/17);
        ImageIO.write(icon,"png",destination);
    }
    public static void main(String[] args) throws Exception {
        var source=Path.of(args[0]);
        var output=Path.of(args[1]);
        Files.createDirectories(output);
        for(String row:Files.readAllLines(output.resolve("index.txt"))) {
            String id=row.split("\\|")[0];
            if(!id.matches("[a-z0-9-]+")) throw new IOException(id);
            File dest=output.resolve(id+".png").toFile();
            if(!Machines.render(id,dest)) render(Files.readString(source.resolve(id+".svg")),dest);
        }
    }
}

// Original Gym Tracker symbols. Draw the load, pivot, support pads and handles
// explicitly so plate-loaded and selectorized machines are distinguishable.
class Machines {
    final Graphics2D g;
    Machines(Graphics2D graphics) { g=graphics; }
    static boolean render(String id, File dest) throws Exception {
        var mask=new BufferedImage(CompileExerciseArt.SIZE, CompileExerciseArt.SIZE, BufferedImage.TYPE_BYTE_GRAY);
        var g=mask.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(CompileExerciseArt.SIZE/240., CompileExerciseArt.SIZE/240.);
        var symbol=new Machines(g);
        try {
            switch(id) {
                case "machine-abdominal-crunch" -> symbol.abs();
                case "plate-loaded-row" -> symbol.row();
                case "plate-loaded-shoulder-press" -> symbol.press();
                case "unloaded-preacher-curl" -> symbol.preacher();
                case "horizontal-leg-press" -> symbol.legPress();
                default -> { return false; }
            }
        } finally { g.dispose(); }
        CompileExerciseArt.save(mask,dest);
        return true;
    }
    void stroke(double weight) {
        g.setStroke(new BasicStroke((float)weight,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
    }
    void outline(Shape s) {
        g.setColor(Color.BLACK); g.fill(s);
        stroke(1.95); g.setColor(Color.WHITE); g.draw(s);
    }
    void body(String data) { outline(CompileExerciseArt.path(data)); }
    void seam(String data) {
        stroke(1.55); g.setColor(Color.WHITE); g.draw(CompileExerciseArt.path(data));
    }
    void pad(double x,double y,double w,double h,double r) {
        outline(new java.awt.geom.RoundRectangle2D.Double(x,y,w,h,r,r));
    }
    void wheel(double x,double y,double rx,double ry) {
        outline(new java.awt.geom.Ellipse2D.Double(x-rx,y-ry,rx*2,ry*2));
    }
    void bar(int x,int y,int x2,int y2,double w) {
        g.setColor(Color.WHITE); stroke(w); g.drawLine(x,y,x2,y2);
        g.setColor(Color.BLACK); stroke(w-3.7); g.drawLine(x,y,x2,y2);
    }
    void plates(int x,int y,int side,double scale) {
        var t=g.getTransform(); g.translate(x,y); g.scale(side*scale,scale);
        wheel(-9,0,18,30); wheel(-3,0,18,30); wheel(4,0,18,30);
        wheel(10,0,18,30); wheel(10,0,13,23); wheel(10,0,5,8);
        bar(11,0,36,0,7); g.setTransform(t);
    }
    void tower(int x,int y,int bottom) {
        pad(x,y,42,bottom-y,15); pad(x+6,y+8,30,bottom-y-14,9);
        seam("M"+(x+21)+" "+(y+10)+"L"+(x+21)+" "+(bottom-16));
        wheel(x+21,y+22,9,9); wheel(x+21,y+22,3,3);
        for(int i=0;i<9;i++) pad(x+5,bottom-12-i*7,32,6.8,2);
    }
    void seat() {
        bar(57,213,57,158,12); pad(23,151,72,13,7);
        pad(12,211,196,9,4); pad(9,216,25,7,3); pad(190,216,23,7,3);
    }
    void legs() {
        body("M62 115C88 119 121 116 131 130C138 142 133 151 139 163L150 191C156 199 170 201 174 204C178 208 172 210 168 210L144 210C137 210 139 205 137 202C123 178 113 173 113 149L66 147Z");
        seam("M119 145C126 145 128 140 129 136M144 196L150 194");
        body("M43 121C31 126 30 148 49 152L105 153C101 172 113 190 114 208L113 216C112 222 121 221 128 221L152 221C159 219 150 214 144 213C136 211 130 205 129 200C126 187 133 173 129 156C130 146 135 137 119 132C102 127 80 120 70 121Z");
        seam("M74 124C85 130 97 136 117 136M103 151C106 146 113 146 117 147M112 157C119 165 119 186 122 196M115 207C119 206 124 206 128 202M147 220L145 217M140 220L138 217");
        body("M36 112C24 129 24 146 42 151L79 155C78 146 86 132 91 126L66 115Z");
        seam("M39 119C57 120 67 120 79 130M42 145C51 149 67 149 74 149");
    }
    void grip(int x,int y,double angle) {
        var t=g.getTransform(); g.translate(x,y); g.rotate(angle);
        pad(-6,-8,13,16,7);
        seam("M1 -4L6 -4M2 0L6 0M1 4L5 4M-6 -1L-1 -6");
        g.setTransform(t);
    }
    void abs() {
        tower(10,19,216);bar(52,93,87,93,9);
        var t=g.getTransform();g.translate(61,0);seatAbs();legs();g.setTransform(t);
        bar(105,159,78,73,9);bar(93,133,79,82,16);
        body("M99 118C88 93 99 62 125 51L137 47L144 37L164 49L154 64C156 75 162 89 151 98L133 123C121 121 105 119 99 118Z");
        seam("M99 92C107 86 110 77 110 71M100 101C108 91 110 97 117 89M104 107L115 102M112 116L123 109");
        body("M140 49C145 24 165 18 179 30C191 41 182 54 175 61L161 70C157 72 151 64 149 56");
        seam("M146 49C147 53 151 57 155 59");
        bar(88,93,156,116,11); wheel(88,93,10,10);wheel(88,93,3,3);
        bar(149,98,169,117,24);
        bar(170,102,187,69,7);bar(154,101,171,68,6);
        grip(164,82,.45);
        body("M137 60C122 55 113 70 118 86C117 97 122 116 131 118C140 121 166 105 176 94L171 83C159 86 148 91 141 97C144 88 150 64 137 60Z");
        seam("M119 83C124 77 135 80 140 83M128 86C127 95 131 103 135 107M138 109C144 101 157 96 163 95");
        grip(175,89,.50);
        bar(150,159,195,189,12);bar(195,189,218,189,9);
        wheel(195,189,8,8);wheel(217,189,13,13);wheel(217,189,4,4);
    }
    void seatAbs() {
        bar(57,212,57,158,12); pad(23,151,72,13,7);
        pad(-52,211,217,9,4);pad(-55,216,22,7,3);pad(155,216,17,7,3);
    }
    void upright() {
        body("M35 115C41 99 39 81 47 65C51 52 63 47 68 39L71 28L91 37L85 54C100 66 103 85 87 95L69 122Z");
        seam("M73 67C82 69 82 84 96 84M52 79C58 88 67 95 74 94M55 103L70 107M51 109L68 113");
        body("M68 34C59 17 76 4 90 10C105 15 99 32 94 45C91 51 81 47 77 43C72 43 70 36 68 34Z");
        seam("M68 38L76 45M84 47L82 53");
    }
    void row() {
        seat();
        bar(127,211,127,171,12);bar(127,170,92,98,12);
        bar(201,213,204,49,12);bar(163,210,204,123,9);
        bar(204,58,152,40,12);bar(152,40,126,85,11);bar(127,85,87,85,7);
        bar(122,75,122,99,7);bar(94,73,97,123,10);
        body("M70 64C82 49 94 62 101 73L122 79L123 93L92 92L75 85Z");
        grip(122,85,0);
        upright();legs();
        bar(85,112,107,69,17);
        bar(202,61,157,83,13);bar(157,83,109,106,9);
        bar(111,92,111,116,7);wheel(202,61,10,10);wheel(202,61,3,3);
        plates(162,75,1,1.28);
        body("M65 54C52 48 43 60 40 69C32 74 22 85 17 91C12 97 20 104 30 105C48 112 77 108 105 110L107 100C92 95 75 90 52 91C61 84 79 66 65 54Z");
        seam("M42 68C48 64 57 67 59 73M28 88C32 87 37 89 43 95M45 99C62 95 78 100 89 102M53 82C47 87 43 85 39 85");
        grip(108,105,-.1);
    }
    void press() {
        pad(92,66,56,99,14);bar(119,213,119,156,12);pad(85,159,70,13,7);
        pad(34,210,172,10,4);
        var t=g.getTransform();
        for(int i=0;i<2;i++) {
            if(i>0) {g.translate(240,0);g.scale(-1,1);}
            bar(47,213,47,75,13);bar(47,184,107,184,8);pad(31,215,31,9,3);
            bar(47,80,61,31,11);bar(61,31,79,11,10);bar(79,11,83,25,9);bar(43,44,66,33,10);
            wheel(47,80,9,9);wheel(47,80,3,3);
            plates(48,44,-1,1.07);
            g.setTransform(t);
        }
        body("M110 68L110 80C101 87 86 84 85 97C84 113 100 120 96 144L144 144C140 121 156 113 155 97C154 84 139 87 130 80L130 68Z");
        body("M106 60C105 36 136 36 134 60C133 72 127 79 120 79C113 79 107 72 106 60Z");
        body("M96 139C108 144 132 144 144 139L156 167L84 167Z");
        for(int i=0;i<2;i++) {
            if(i>0) {g.translate(240,0);g.scale(-1,1);}
            body("M103 88C100 81 94 79 92 73C94 64 90 51 88 42L87 27L76 26C75 42 67 53 72 70C69 86 77 101 89 109L98 104");
            seam("M74 63C74 57 78 47 79 43M79 69C77 82 80 88 85 91M88 74C87 83 93 88 97 92M89 98C96 97 97 90 100 91M103 86L118 94M96 103C100 111 114 112 119 106L120 95M99 118L108 122M100 127L106 132M111 115L117 115M111 123L117 123M111 132L117 132");
            bar(65,26,97,26,8);grip(81,26,-1.57);
            body("M94 144C82 143 65 145 64 158C63 168 65 173 62 183L57 207C58 215 49 221 46 226C43 232 58 233 68 229L80 221L78 210C81 194 90 188 87 168L110 164L120 165");
            seam("M92 148C106 149 108 161 108 165M69 160C72 156 83 158 84 163M65 171C67 183 63 198 63 206M77 176C78 185 73 192 71 202M57 213L72 217M53 230L55 226M60 229L62 225M73 150C77 149 85 147 89 151");
            g.setTransform(t);
        }
    }
    void preacher() {
        seat();
        bar(153,211,153,122,11);bar(153,121,101,97,10);
        bar(92,70,140,116,21);
        body("M74 66L111 96L147 64L154 71L112 116L68 80Z");
        upright();legs();
        bar(91,74,140,116,20);
        body("M64 52C48 50 44 65 55 80L103 119C114 126 122 113 126 99L138 69L128 63C119 72 106 86 106 94C94 83 80 49 64 52Z");
        seam("M54 74C56 65 67 63 74 69M72 78C80 94 89 99 101 104M114 107C114 94 119 84 127 77");
        bar(91,73,202,48,9);bar(92,73,118,67,12);bar(173,54,201,48,12);
        grip(132,65,1.34);grip(158,58,1.34);
    }
    void legPress() {
        tower(187,25,208);pad(9,207,223,10,4);
        bar(18,197,170,197,10);bar(60,193,60,145,12);
        bar(46,151,21,58,11);bar(41,133,22,62,19);pad(31,143,68,14,9);
        bar(170,198,163,98,11);bar(158,136,168,69,13);
        body("M54 49L70 55L68 68C87 79 82 100 89 114L54 122C44 113 35 74 43 69Z");
        body("M45 47C31 21 68 12 73 37C76 57 66 68 53 57Z");
        body("M76 115L91 84C98 72 108 71 117 80L145 100L157 85C164 84 161 94 157 116C156 120 145 119 142 115L113 105L94 137Z");
        body("M65 123C81 109 88 89 105 88C117 87 141 119 146 122L157 111C162 109 161 117 160 121L153 143C150 148 141 142 137 139C125 138 106 130 101 115L82 143L57 140Z");
        body("M47 109C41 126 42 143 54 143L83 143L98 117L81 105Z");
        seam("M53 137L80 137M89 110L82 120M104 97C106 95 111 98 114 103M112 117C119 119 127 132 136 132M70 79C69 87 77 92 78 95");
        bar(26,146,86,146,8);
        body("M56 70C43 63 37 79 42 93C44 113 51 130 67 144L77 140L61 103C63 82 63 72 56 70Z");
        seam("M43 87C46 81 54 81 60 88M49 102L55 114M58 116L65 132");grip(74,144,1.55);
        bar(163,170,200,170,6);
    }
}
