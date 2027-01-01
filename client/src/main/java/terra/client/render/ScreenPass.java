package terra.client.render;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.VertexAttributes.Usage;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.utils.Disposable;

/** Rechteck über das ganze Bild, auf dem die Shader der einzelnen Durchgänge laufen. */
final class ScreenPass implements Disposable {
    private final Mesh quad = new Mesh(true, 4, 0, new VertexAttribute(Usage.Position, 2, ShaderProgram.POSITION_ATTRIBUTE));

    ScreenPass() {
        quad.setVertices(new float[] {-1, -1, 1, -1, -1, 1, 1, 1});
    }

    /** Der Shader muss schon aktiv und mit allen Werten versorgt sein. */
    void draw(ShaderProgram shader) {
        quad.render(shader, GL20.GL_TRIANGLE_STRIP);
    }

    static void bind(ShaderProgram shader, String uniform, Texture texture, int unit) {
        texture.bind(unit);
        shader.setUniformi(uniform, unit);
    }

    static FrameBuffer target(int width, int height, Texture.TextureFilter filter) {
        FrameBuffer buffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
        buffer.getColorBufferTexture().setFilter(filter, filter);
        buffer.getColorBufferTexture().setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge);
        return buffer;
    }

    @Override
    public void dispose() {
        quad.dispose();
    }
}
