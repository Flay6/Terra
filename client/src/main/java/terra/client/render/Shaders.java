package terra.client.render;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.utils.Disposable;

/** Lädt Shader aus assets/shaders und gibt sie am Ende wieder frei. */
final class Shaders implements Disposable {
    private final List<ShaderProgram> programs = new ArrayList<>();

    ShaderProgram load(String vertex, String fragment) {
        ShaderProgram program = new ShaderProgram(
                Gdx.files.internal("shaders/" + vertex + ".vert"),
                Gdx.files.internal("shaders/" + fragment + ".frag"));
        if (!program.isCompiled()) {
            throw new IllegalStateException("Shader " + vertex + "/" + fragment + ": " + program.getLog());
        }
        programs.add(program);
        return program;
    }

    @Override
    public void dispose() {
        programs.forEach(ShaderProgram::dispose);
    }
}
