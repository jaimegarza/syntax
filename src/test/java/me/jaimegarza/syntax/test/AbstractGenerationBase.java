/*
 Syntax is distributed under the Revised, or 3-clause BSD license
 ===============================================================================
 Copyright (c) 1985, 2012, 2016, 2026, 2027, Jaime Garza
 All rights reserved.
 
 Redistribution and use in source and binary forms, with or without
 modification, are permitted provided that the following conditions are met:
     * Redistributions of source code must retain the above copyright
       notice, this list of conditions and the following disclaimer.
     * Redistributions in binary form must reproduce the above copyright
       notice, this list of conditions and the following disclaimer in the
       documentation and/or other materials provided with the distribution.
     * Neither the name of the copyright holder nor the
       names of its contributors may be used to endorse or promote products
       derived from this software without specific prior written permission.
 
 THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER BE LIABLE FOR ANY
 DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 ===============================================================================
*/
package me.jaimegarza.syntax.test;

import java.io.File;
import java.io.IOException;
import java.io.Reader;

import javax.script.Invocable;
import javax.script.ScriptEngine;
import javax.script.ScriptEngineManager;
import javax.script.ScriptException;

import me.jaimegarza.syntax.Syntax;
import me.jaimegarza.syntax.env.Environment;
import me.jaimegarza.syntax.exception.AnalysisException;
import me.jaimegarza.syntax.exception.OutputException;
import me.jaimegarza.syntax.exception.ParsingException;
import me.jaimegarza.syntax.language.Language;

import org.apache.commons.jci.compilers.CompilationResult;
import org.apache.commons.jci.problems.CompilationProblem;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public abstract class AbstractGenerationBase extends AbstractTestBase {

  protected void generateLanguageFile(String[] args) throws ParsingException, AnalysisException, OutputException {
    Environment environment = new Environment("Syntax", setupFileArguments(args));
    Syntax syntax = new Syntax(environment);
    syntax.executeInternal();
    environment.release();
  }

  protected CompilationResult compileJavaFile(File source, File sourceDir) {
    // The Eclipse compiler bundled with commons-jci predates the module
    // system and cannot resolve java.lang on JDK 21, so use the JDK's own
    // compiler and adapt its diagnostics to CompilationProblem.
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<JavaFileObject>();
    StandardJavaFileManager fileManager = compiler.getStandardFileManager(diagnostics, null, null);
    Iterable<? extends JavaFileObject> units =
        fileManager.getJavaFileObjectsFromFiles(Arrays.asList(new File(sourceDir, source.getName())));
    List<String> options = Arrays.asList("-d", sourceDir.getPath());
    compiler.getTask(null, fileManager, diagnostics, options, null, units).call();
    List<CompilationProblem> problems = new ArrayList<CompilationProblem>();
    for (final Diagnostic<? extends JavaFileObject> diagnostic : diagnostics.getDiagnostics()) {
      problems.add(new CompilationProblem() {
        public boolean isError() {
          return diagnostic.getKind() == Diagnostic.Kind.ERROR;
        }
        public String getFileName() {
          return diagnostic.getSource() == null ? "" : diagnostic.getSource().getName();
        }
        public int getStartLine() {
          return (int) diagnostic.getLineNumber();
        }
        public int getStartColumn() {
          return (int) diagnostic.getColumnNumber();
        }
        public int getEndLine() {
          return (int) diagnostic.getLineNumber();
        }
        public int getEndColumn() {
          return (int) diagnostic.getColumnNumber();
        }
        public String getMessage() {
          return diagnostic.getMessage(null);
        }
        public String toString() {
          return getFileName() + " (" + getStartLine() + ":" + getStartColumn() + ") : " + getMessage();
        }
      });
    }
    return new CompilationResult(problems.toArray(new CompilationProblem[0]));
  }


  /**
   * For packed servers, execute the single parser routine that calculates
   * the total, in the javascript produced by syntax.
   * 
   * @param reader is the script of the reader
   * @return the string with the result
   * @throws ScriptException on any scripting error
   * @throws NoSuchMethodException if the calculate routine cannot be found.
   */
  protected String executeScript(Reader reader) throws ScriptException, NoSuchMethodException {
    Invocable script = getInvocableScript(reader);
    
    Object objectResult = script.invokeFunction("calculate");
    String result = (String) objectResult;
    System.out.println("script result=" + result);
    return result;
  }

  /**
   * Return a javascript invocable
   * @param reader is the source of the script
   * @return the script. invoke methods on it
   * @throws ScriptException on any script error
   */
  protected Invocable getInvocableScript(Reader reader) throws ScriptException {
    ScriptEngineManager manager = new ScriptEngineManager();
    ScriptEngine engine = manager.getEngineByName("nashorn");
    
    engine.eval(reader);
    Invocable invocable = (Invocable) engine;
   return invocable;
  }

  public void setUp(Language language, String basename) throws IOException {
    System.out.println("filenames:");
    switch (language) {
      case java:
        tmpLanguageFile = createTmpFile(basename + ".java", "output implementation file");
        tmpGrammarFile = createTmpFile(basename + ".html", "grammar file");
        tmpIncludeFile = createTmpFile(basename + "Intf.java", "interface file");
        break;
      case C:
        tmpLanguageFile = createTmpFile(basename + ".c", "output implementation file");
        tmpGrammarFile = createTmpFile(basename + ".html", "grammar file");
        tmpIncludeFile = createTmpFile(basename + ".h", "include file");
        break;
      case pascal:
        tmpLanguageFile = createTmpFile(basename + ".pas", "output implementation file");
        tmpGrammarFile = createTmpFile(basename + ".html", "grammar file");
        tmpIncludeFile = createTmpFile(basename + ".inc", "include file");
        break;
      case javascript:
        tmpLanguageFile = createTmpFile(basename + ".js", "output implementation file");
        tmpGrammarFile = createTmpFile(basename + ".html", "grammar file");
        tmpIncludeFile = createTmpFile(basename + "intf.js", "include file");
        break;
    }
  }

  public void tearDown() {
    // removeTmpFile(tmpLanguageFile);
    // removeTmpFile(tmpGrammarFile);
    // removeTmpFile(tmpIncludeFile);
  }
}
