/*
 * Copyright 2020-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.verificationgentleman.gradle.hdvl.systemverilog

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.verificationgentleman.gradle.hdvl.FunctionalTestRunner
import spock.lang.Ignore
import spock.lang.Specification
import spock.lang.TempDir
import spock.util.io.FileSystemFixture

import java.nio.file.Files
import java.util.zip.ZipFile

import static org.gradle.testkit.runner.TaskOutcome.NO_SOURCE
import static org.gradle.testkit.runner.TaskOutcome.SUCCESS
import static org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE

class SystemVerilogPluginSpec extends Specification {
    @TempDir FileSystemFixture testProjectDir
    File buildFile

    def setup() {
        testProjectDir.create {
            file('build.gradle') << """
                plugins {
                    id 'com.verificationgentleman.gradle.hdvl.systemverilog'
                }
            """
        }
        buildFile = testProjectDir.resolve('build.gradle').toFile()
    }

    /**
     * Creates a new project in a new directory, with a standard layout.
     *
     * @param name The project name
     * @return The build file of the project
     */
    def newStandardProject(String name) {
        testProjectDir.create {
            dir(name) {
                file('build.gradle') << """
                    plugins {
                        id 'com.verificationgentleman.gradle.hdvl.systemverilog'
                    }
                """
                dir('src/main/sv') {
                    file("${name}.sv") << ''
                }
            }
        }

        return testProjectDir.resolve("$name/build.gradle").toFile()
    }

    def "can successfully import the plugin"() {
        when:
        def result = FunctionalTestRunner.create()
                .withProjectDir(testProjectDir.currentPath.toFile())
                .build()

        then:
        result.task(":help").outcome == SUCCESS
    }

    def "can access 'sourceSets' property"() {
        buildFile << """
            task assertProps {
                doLast {
                    assert project.sourceSets != null
                }
            }
        """

        when:
        def result = FunctionalTestRunner.create()
                .withProjectDir(testProjectDir.currentPath.toFile())
                .withArguments('assertProps')
                .build()

        then:
        result.task(":assertProps").outcome == SUCCESS
    }

    def "can configure a source set"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('dummy.sv') << ''
            }
        }

        buildFile << """
            sourceSets {
                main
            }

            task copy(type: Copy) {
                from sourceSets.main.sv.files
                into 'build'
            }
        """

        when:
        def result = FunctionalTestRunner.create()
                .withProjectDir(testProjectDir.currentPath.toFile())
                .withArguments('copy')
                .build()

        then:
        result.task(":copy").outcome == SUCCESS
        testProjectDir.resolve('build/dummy.sv').toFile().exists()
    }

    def "source set ignores 'svh' files"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('dummy.sv') << ''
                file('dummy.svh') << ''
            }
        }

        buildFile << """
            sourceSets {
                main
            }

            task copy(type: Copy) {
                from sourceSets.main.sv.files
                into 'build'
            }
        """

        when:
        def result = FunctionalTestRunner.create()
                .withProjectDir(testProjectDir.currentPath.toFile())
                .withArguments('copy')
                .build()

        then:
        result.task(":copy").outcome == SUCCESS
        !(testProjectDir.resolve('build/dummy.svh').toFile().exists())
    }

    def "can specify a source set source directory using a closure"() {
        testProjectDir.create {
            dir('sv') {
                file('dummy.sv') << ''
            }
        }

        buildFile << """
            sourceSets {
                main {
                    sv {
                        srcDirs = ['sv']
                    }
                }
            }

            task copy(type: Copy) {
                from sourceSets.main.sv.files
                into 'build'
            }
        """

        when:
        def result = FunctionalTestRunner.create()
                .withProjectDir(testProjectDir.currentPath.toFile())
                .withArguments('copy')
                .build()

        then:
        result.task(":copy").outcome == SUCCESS
        testProjectDir.resolve('build/dummy.sv').toFile().exists()
    }

    def "can specify a source set source exported header directory using a closure"() {
        testProjectDir.create {
            dir('sv') {
                file('dummy.svh') << ''
            }
        }

        buildFile << """
            sourceSets {
                main {
                    svHeaders {
                        srcDirs = ['sv']
                    }
                }
            }

            task copy(type: Copy) {
                from sourceSets.main.svHeaders.files
                into 'build'
            }
        """

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('copy')
            .build()

        then:
        result.task(":copy").outcome == SUCCESS
        testProjectDir.resolve('build/dummy.svh').toFile().exists()
    }

    def "'main' source set is added by the plugin"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('dummy.sv') << ''
            }
        }

        buildFile << """
            task copy(type: Copy) {
                from sourceSets.main.sv.files
                into 'build'
            }
        """

        when:
        def result = FunctionalTestRunner.create()
                .withProjectDir(testProjectDir.currentPath.toFile())
                .withArguments('copy')
                .build()

        then:
        result.task(":copy").outcome == SUCCESS
        testProjectDir.resolve('build/dummy.sv').toFile().exists()
    }

    def "can specify a source set source exclude using an action"() {
        // XXX Most tests use 'build.gradle', but in this test we want to use a Kotlin build script. It seems like
        // overkill to create a new test class just fo this.
        setup:
        testProjectDir.resolve('build.gradle').toFile().delete()

        testProjectDir.create {
            dir('src/main/sv') {
                file('dummy.sv') << ''
            }
            file('build.gradle.kts') << """
                import com.verificationgentleman.gradle.hdvl.systemverilog.sv

                plugins {
                    id("com.verificationgentleman.gradle.hdvl.systemverilog")
                }

                sourceSets {
                    main {
                        sv.exclude("**/dummy.sv")
                    }
                }

                tasks.register<Copy>("copy") {
                    from(sourceSets.main.get().sv.files)
                    include("*")
                    into("build")
                }
            """
        }

        when:
        def result = FunctionalTestRunner.create()
                .withProjectDir(testProjectDir.currentPath.toFile())
                .withArguments('copy')
                .build()

        then:
        result.task(":copy").outcome == NO_SOURCE
    }

    def "can specify a source set exported header source exclude using an action"() {
        // XXX Most tests use 'build.gradle', but in this test we want to use a Kotlin build script. It seems like
        // overkill to create a new test class just fo this.
        setup:
        testProjectDir.resolve('build.gradle').toFile().delete()

        testProjectDir.create {
            dir('src/main/sv_headers') {
                file('dummy.svh') << ''
            }
            file('build.gradle.kts') << """
                import com.verificationgentleman.gradle.hdvl.systemverilog.svHeaders

                plugins {
                    id("com.verificationgentleman.gradle.hdvl.systemverilog")
                }

                sourceSets {
                    main {
                        svHeaders.exclude("**/dummy.svh")
                    }
                }

                tasks.register<Copy>("copy") {
                    from(sourceSets.main.get().svHeaders.files)
                    include("*")
                    into("build")
                }
            """
        }

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('copy')
            .build()

        then:
        result.task(":copy").outcome == NO_SOURCE
    }

    def "'genXrunArgsFile' task produces output"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('dummy.sv') << ''
            }
        }

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genXrunArgsFile')
            .build()

        then:
        result.task(":genXrunArgsFile").outcome == SUCCESS
        testProjectDir.resolve('build/xrun_args.f').toFile().exists()
    }

    def "'genXrunArgsFile' task writes compile files to args file"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('dummy.sv') << ''
            }
        }

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genXrunArgsFile')
            .build()

        then:
        testProjectDir.resolve('build/xrun_args.f').toFile().text.contains('src/main/sv/dummy.sv')
    }

    def "'genXrunArgsFile' task writes private include directories to args file"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('dummy.sv') << ''
            }
        }

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genXrunArgsFile')
            .build()

        then:
        def lines = testProjectDir.resolve('build/xrun_args.f').toFile().text.split("\n")
        def lineWithIncdir = lines.find { it.contains('-incdir') }
        lineWithIncdir != null
        lineWithIncdir.endsWith("src/main/sv")
    }

    def "'genXrunArgsFile' task writes private include directories to args file after re-configure of source dirs"() {
        testProjectDir.create {
            dir('sv') {
                file('dummy.sv') << ''
            }
        }

        buildFile << """
            sourceSets {
                main {
                    sv {
                        srcDirs = ['sv']
                    }
                }
            }
        """

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genXrunArgsFile')
            .build()

        then:
        def lines = testProjectDir.resolve('build/xrun_args.f').toFile().text.split("\n")
        def lineWithIncdir = lines.find { it.contains('-incdir') }
        lineWithIncdir != null
        !lineWithIncdir.contains("src")
        !lineWithIncdir.contains("main")
        lineWithIncdir.endsWith("sv")
    }

    def "args file tasks ignore build outputs when the project directory is a source directory"() {
        testProjectDir.create {
            file('dummy.sv') << ''
        }
        buildFile << """
            sourceSets.main.sv.srcDir '.'
            layout.buildDirectory.set(layout.projectDirectory.dir('out'))
        """
        def runner = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genXrunArgsFile', 'genQrunArgsFile')

        when:
        def result = runner.build()

        then:
        result.task(":genXrunArgsFile").outcome == SUCCESS
        result.task(":genQrunArgsFile").outcome == SUCCESS
        testProjectDir.resolve('out/xrun_args.f').toFile().text.contains("-incdir ${testProjectDir.currentPath}\n")
        testProjectDir.resolve('out/qrun_args.f').toFile().text.contains("+incdir+${testProjectDir.currentPath}\n")

        when:
        testProjectDir.resolve('out/unrelated.f').toFile() << 'unrelated output'
        def rerun = runner.build()

        then:
        rerun.task(":genXrunArgsFile").outcome == UP_TO_DATE
        rerun.task(":genQrunArgsFile").outcome == UP_TO_DATE
    }

    def "'genXrunArgsFile' task skips empty private include directories"() {
        testProjectDir.create {
            dir('sv') {
                file('dummy.sv') << ''
            }
        }

        buildFile << """
            sourceSets {
                main {
                    sv {
                        srcDirs 'sv'
                    }
                }
            }
        """

        // No `src/main/sv` directory, but it still is a `srcDir`

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genXrunArgsFile')
            .build()

        then:
        def lines = testProjectDir.resolve('build/xrun_args.f').toFile().text.split("\n")
        !lines.any { it.contains('src/main/sv') }
    }

    def "'genXrunArgsFile' task doesn't write private include directories to args file if they have no SV files"() {
        testProjectDir.create {
            dir('sv') {
                file('dummy.sv') << ''
            }
            dir('src/main/sv')
        }

        buildFile << """
            sourceSets {
                main {
                    sv {
                        srcDirs 'sv', 'src/main/sv'
                    }
                }
            }
        """

        // `src/main/sv` directory exists but is empty

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genXrunArgsFile')
            .build()

        then:
        def lines = testProjectDir.resolve('build/xrun_args.f').toFile().text.split("\n")
        !lines.any { it.contains('src/main/sv') }
    }

    def "'genXrunArgsFile' task writes exported header directories to args file"() {
        testProjectDir.create {
            dir('src/main/sv_headers') {
                file('dummy.svh') << ''
            }
        }

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genXrunArgsFile')
            .build()

        then:
        def lines = testProjectDir.resolve('build/xrun_args.f').toFile().text.split("\n")
        def linesWithIncdir = lines.findAll { it.contains('-incdir') }
        !linesWithIncdir.isEmpty()
        linesWithIncdir.any { it.endsWith("src/main/sv_headers") }
    }

    def "'genXrunArgsFile' task doesn't write exported header directories to args file if they have no SV files"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('dummy.sv') << ''
            }
            dir('src/main/sv_headers')
        }

        // 'src/main/sv_headers' exists but is empty

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genXrunArgsFile')
            .build()

        then:
        def lines = testProjectDir.resolve('build/xrun_args.f').toFile().text.split("\n")
        !lines.any { it.contains('src/main/sv_headers') }
    }

    def "'genXrunArgsFile' task doesn't write exported header directories to args file if none exist"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('dummy.sv') << ''
            }
        }

        // No 'src/main/sv_headers' directory

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genXrunArgsFile')
            .build()

        then:
        def lines = testProjectDir.resolve('build/xrun_args.f').toFile().text.split("\n")
        !lines.any { it.contains('src/main/sv_headers') }
    }

    def "'genXrunArgsFile' task indents entries in makelib block"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('dummy.sv') << ''
            }
        }

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genXrunArgsFile')
            .build()

        then:
        def lines = testProjectDir.resolve('build/xrun_args.f').toFile().text.split('\n')
        lines.findAll { !it.contains('-makelib') && !it.contains('-endlib') }.each {
            assert it.startsWith('  ')
        }
    }

    def "'genFullXrunArgsFile' task consumes output of 'genXrunArgsFile"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('dummy.sv') << ''
            }
        }

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genFullXrunArgsFile')
            .build()

        then:
        result.task(":genXrunArgsFile").outcome == SUCCESS
        result.task(":genFullXrunArgsFile").outcome == SUCCESS
        testProjectDir.resolve('build/full_xrun_args.f').toFile().exists()
        testProjectDir.resolve('build/full_xrun_args.f').toFile().text.contains('build/xrun_args.f')
    }

    def "'argsFiles' artifacts produced by direct dependencies are consumed by main project in 'genFullXrunArgsFile'"() {
        setup:
        buildFile.delete()

        testProjectDir.create {
            file('settings.gradle') << """
                include 'directDependency'
                include 'mainProject'
            """
        }

        File directDependencyBuildFile = newStandardProject('directDependency')

        File mainProjectBuildFile = newStandardProject('mainProject')
        mainProjectBuildFile << """
            dependencies {
                compile project(':directDependency')
            }
        """

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments(':mainProject:genFullXrunArgsFile')
            .build()

        then:
        result.task(":directDependency:genXrunArgsFile").outcome == SUCCESS
        result.task(":mainProject:genXrunArgsFile").outcome == SUCCESS
        result.task(":mainProject:genFullXrunArgsFile").outcome == SUCCESS
        testProjectDir.resolve('mainProject/build/full_xrun_args.f').toFile().text.contains('directDependency/build/xrun_args.f')
        testProjectDir.resolve('mainProject/build/full_xrun_args.f').toFile().text.contains('mainProject/build/xrun_args.f')
    }

    def "'argsFiles' artifacts produced by transitive dependencies are consumed in 'genFullXrunArgsFile'"() {
        setup:
        buildFile.delete()

        testProjectDir.create {
            file('settings.gradle') << """
                include 'transitiveDependency'
                include 'directDependency'
                include 'mainProject'
            """
        }

        File transitiveDependencyBuildFile = newStandardProject('transitiveDependency')

        File directDependencyBuildFile = newStandardProject('directDependency')
        directDependencyBuildFile << """
            dependencies {
                compile project(':transitiveDependency')
            }
        """

        File mainProjectBuildFile = newStandardProject('mainProject')
        mainProjectBuildFile << """
            dependencies {
                compile project(':directDependency')
            }
        """

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments(':mainProject:genFullXrunArgsFile')
            .build()

        then:
        result.task(":transitiveDependency:genXrunArgsFile").outcome == SUCCESS
        result.task(":directDependency:genXrunArgsFile").outcome == SUCCESS
        result.task(":mainProject:genXrunArgsFile").outcome == SUCCESS
        result.task(":mainProject:genFullXrunArgsFile").outcome == SUCCESS
        testProjectDir.resolve('mainProject/build/full_xrun_args.f').toFile().text.contains('transitiveDependency/build/xrun_args.f')
        testProjectDir.resolve('mainProject/build/full_xrun_args.f').toFile().text.contains('directDependency/build/xrun_args.f')
        testProjectDir.resolve('mainProject/build/full_xrun_args.f').toFile().text.contains('mainProject/build/xrun_args.f')
    }

    def "'argsFiles' are consumed in dependency order"() {
        setup:
        buildFile.delete()

        testProjectDir.create {
            file('settings.gradle') << """
                include 'transitiveDependency'
                include 'directDependency'
                include 'mainProject'
            """
        }

        File transitiveDependencyBuildFile = newStandardProject('transitiveDependency')

        File directDependencyBuildFile = newStandardProject('directDependency')
        directDependencyBuildFile << """
            dependencies {
                compile project(':transitiveDependency')
            }
        """

        File mainProjectBuildFile = newStandardProject('mainProject')
        mainProjectBuildFile << """
            dependencies {
                compile project(':directDependency')
            }
        """

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments(':mainProject:genFullXrunArgsFile')
            .build()

        then:
        def lines = testProjectDir.resolve('mainProject/build/full_xrun_args.f').toFile().text.split('\n')
        def transitiveDependencyIdx = lines.findIndexOf {
            it.contains('transitiveDependency/build/xrun_args.f')
        }
        transitiveDependencyIdx != -1
        def directDependencyIdx = lines.findIndexOf(transitiveDependencyIdx) {
            it.contains('directDependency/build/xrun_args.f')
        }
        directDependencyIdx != -1
        def mainProjectIdx = lines.findIndexOf(transitiveDependencyIdx) {
            it.contains('mainProject/build/xrun_args.f')
        }
        mainProjectIdx != -1
    }

    def "custom source set has own 'genXrunArgsFile' task"() {
        buildFile << """
            sourceSets {
                dummy
            }
        """

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('tasks', '--all')
            .build()

        then:
        result.task(":tasks").outcome == SUCCESS
        result.output.contains('genDummyXrunArgsFile')
    }

    def "'genXrunArgsFile' task for custom source set produces args file"() {
        testProjectDir.create {
            dir('src/dummy/sv') {
                file('dummy.sv') << ''
            }
        }

        buildFile << """
            sourceSets {
                dummy {
                   sv {
                       srcDir 'src/dummy/sv'
                   }
                }
            }
        """

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genDummyXrunArgsFile')
            .build()

        then:
        result.task(":genDummyXrunArgsFile").outcome == SUCCESS
        testProjectDir.resolve("build/dummy_xrun_args.f").toFile().exists()
        testProjectDir.resolve("build/dummy_xrun_args.f").toFile().text.contains('dummy.sv')
    }

    def "'genXrunArgsFile' tasks when custom source set present produce correct args file"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('main.sv') << ''
            }
            dir('src/dummy/sv') {
                file('dummy.sv') << ''
            }
        }

        buildFile << """
            sourceSets {
                dummy {
                   sv {
                       srcDir 'src/dummy/sv'
                   }
                }
            }
        """

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genDummyXrunArgsFile', 'genXrunArgsFile')
            .build()

        then:
        testProjectDir.resolve("build/xrun_args.f").toFile().text.contains('main.sv')
        testProjectDir.resolve("build/dummy_xrun_args.f").toFile().text.contains('dummy.sv')
    }

    def "'genQrunArgsFile' task produces output"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('dummy.sv') << ''
            }
        }

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genQrunArgsFile')
            .build()

        then:
        result.task(":genQrunArgsFile").outcome == SUCCESS
        testProjectDir.resolve('build/qrun_args.f').toFile().exists()
    }

    def "'genQrunArgsFile' task uses 'work' as name for library"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('dummy.sv') << ''
            }
        }

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genQrunArgsFile')
            .build()

        then:
        testProjectDir.resolve('build/qrun_args.f').toFile().text.contains('-makelib work\n')
    }

    def "'genQrunArgsFile' task writes private include directories to args file"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('dummy.sv') << ''
            }
        }

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genQrunArgsFile')
            .build()

        then:
        def lines = testProjectDir.resolve('build/qrun_args.f').toFile().text.split("\n")
        def lineWithIncdir = lines.find { it.contains('+incdir+') }
        lineWithIncdir != null
        lineWithIncdir.endsWith("src/main/sv")
        !lineWithIncdir.any { it.contains('+ ') }
    }

    def "'genQrunArgsFile' task writes exported header directories to args file"() {
        testProjectDir.create {
            dir('src/main/sv_headers') {
                file('dummy.svh') << ''
            }
        }

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genQrunArgsFile')
            .build()

        then:
        def lines = testProjectDir.resolve('build/qrun_args.f').toFile().text.split("\n")
        def linesWithIncdir = lines.findAll { it.contains('+incdir+') }
        !linesWithIncdir.isEmpty()
        linesWithIncdir.any { it.endsWith("src/main/sv_headers") }
        !linesWithIncdir.any { it.contains('+ ') }
    }

    def "'genQrunArgsFile' task doesn't write exported header directories to args file if they have no SV files"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('dummy.sv') << ''
            }
            dir('src/main/sv_headers')
        }

        // 'src/main/sv_headers' exists but is empty

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genQrunArgsFile')
            .build()

        then:
        def lines = testProjectDir.resolve('build/qrun_args.f').toFile().text.split("\n")
        !lines.any { it.contains('src/main/sv_headers') }
    }

    def "'genFullQrunArgsFile' task consumes output of 'genQrunArgsFile"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('dummy.sv') << ''
            }
        }

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments('genFullQrunArgsFile')
            .build()

        then:
        result.task(":genQrunArgsFile").outcome == SUCCESS
        result.task(":genFullQrunArgsFile").outcome == SUCCESS
        testProjectDir.resolve('build/full_qrun_args.f').toFile().exists()
        testProjectDir.resolve('build/full_qrun_args.f').toFile().text.contains('build/qrun_args.f')
    }

    def "'argsFiles' artifacts produced by direct dependencies are consumed by main project in 'genFullQrunArgsFile'"() {
        setup:
        buildFile.delete()

        testProjectDir.create {
            file('settings.gradle') << """
                include 'directDependency'
                include 'mainProject'
            """
        }

        File directDependencyBuildFile = newStandardProject('directDependency')

        File mainProjectBuildFile = newStandardProject('mainProject')
        mainProjectBuildFile << """
            dependencies {
                compile project(':directDependency')
            }
        """

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments(':mainProject:genFullQrunArgsFile')
            .build()

        then:
        result.task(":directDependency:genQrunArgsFile").outcome == SUCCESS
        result.task(":mainProject:genQrunArgsFile").outcome == SUCCESS
        result.task(":mainProject:genFullQrunArgsFile").outcome == SUCCESS
        testProjectDir.resolve('mainProject/build/full_qrun_args.f').toFile().text
                .contains('directDependency/build/qrun_args.f')
        testProjectDir.resolve('mainProject/build/full_qrun_args.f').toFile().text
                .contains('mainProject/build/qrun_args.f')
    }

    def "only qrun 'argsFiles' artifacts are consumed by main project in 'genFullQrunArgsFile'"() {
        setup:
        buildFile.delete()

        testProjectDir.create {
            file('settings.gradle') << """
                include 'directDependency'
                include 'mainProject'
            """
        }

        File directDependencyBuildFile = newStandardProject('directDependency')

        File mainProjectBuildFile = newStandardProject('mainProject')
        mainProjectBuildFile << """
            dependencies {
                compile project(':directDependency')
            }
        """

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments(':mainProject:genFullQrunArgsFile')
            .build()

        then:
        result.task(":directDependency:genQrunArgsFile").outcome == SUCCESS
        result.task(":mainProject:genQrunArgsFile").outcome == SUCCESS
        result.task(":mainProject:genFullQrunArgsFile").outcome == SUCCESS
        testProjectDir.resolve('mainProject/build/full_qrun_args.f').toFile().readLines().each { String line ->
            if (line.contains('args.f')) {
                assert line.contains('qrun_args.f')
            }
        }
    }

    def "can write sv source to compile spec file"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('main.sv') << ''
            }
        }

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments(':writeCompileSpecFile')
            .build()

        then:
        def compileSpecFile = testProjectDir.resolve('build/compile-spec.json').toFile()
        compileSpecFile.exists()
        JsonNode compileSpec = new ObjectMapper().readTree(compileSpecFile)
        JsonNode svSourceFiles = compileSpec.get("svSourceFiles")
        svSourceFiles.isArray()
        svSourceFiles.size() == 1
        svSourceFiles.get(0).asText() == 'src/main/sv/main.sv'
    }

    def "archive with source file contains compile spec"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('main.sv') << ''
            }
        }

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments(':hdvlSourcesArchive')
            .build()

        then:
        testProjectDir.resolve('build/hdvl-sources.zip').toFile().exists()
        def zipFile = new ZipFile(testProjectDir.resolve('build/hdvl-sources.zip').toFile())
        def entries = zipFile.entries().findAll { !it.directory }
        entries.size() == 2
        entries[0].name == '.gradle-hdvl/compile-spec.json'
    }

    def "can produce archive with source file"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('main.sv') << ''
            }
        }

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments(':hdvlSourcesArchive')
            .build()

        then:
        testProjectDir.resolve('build/hdvl-sources.zip').toFile().exists()
        def zipFile = new ZipFile(testProjectDir.resolve('build/hdvl-sources.zip').toFile())
        def entries = zipFile.entries().findAll { !it.directory }
        entries.size() == 2
        entries[1].name == 'src/main/sv/main.sv'
    }

    def "can produce archive with source file in custom location"() {
        testProjectDir.create {
            dir('sv') {
                file('main.sv') << ''
            }
        }

        buildFile << """
        sourceSets.main.sv.srcDirs = ['sv']
        """

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments(':hdvlSourcesArchive')
            .build()

        then:
        testProjectDir.resolve('build/hdvl-sources.zip').toFile().exists()
        def zipFile = new ZipFile(testProjectDir.resolve('build/hdvl-sources.zip').toFile())
        def entries = zipFile.entries().findAll { !it.directory }
        entries.size() == 2
        entries[1].name == 'sv/main.sv'
    }

    def "can produce archive with private header"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('main.sv') << ''
                file('private_header.svh') << ''
            }
        }

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments(':hdvlSourcesArchive')
            .build()

        then:
        testProjectDir.resolve('build/hdvl-sources.zip').toFile().exists()
        def zipFile = new ZipFile(testProjectDir.resolve('build/hdvl-sources.zip').toFile())
        def entries = zipFile.entries().findAll { !it.directory }
        entries.size() == 3
        entries[1].name == 'src/main/sv/main.sv'
        entries[2].name == 'src/main/sv/private_header.svh'
    }

    def "can produce archive with private header in custom location"() {
        testProjectDir.create {
            dir('sv') {
                file('main.sv') << ''
                file('private_header.svh') << ''
            }
        }

        buildFile << """
        sourceSets.main.sv.srcDirs = ['sv']
        """

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments(':hdvlSourcesArchive')
            .build()

        then:
        testProjectDir.resolve('build/hdvl-sources.zip').toFile().exists()
        def zipFile = new ZipFile(testProjectDir.resolve('build/hdvl-sources.zip').toFile())
        def entries = zipFile.entries().findAll { !it.directory }
        entries.size() == 3
        entries[1].name == 'sv/main.sv'
        entries[2].name == 'sv/private_header.svh'
    }

    def "can produce archive with exported header"() {
        testProjectDir.create {
            dir('src/main/sv_headers') {
                file('exported_header.svh') << ''
            }
        }

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments(':hdvlSourcesArchive')
            .build()

        then:
        testProjectDir.resolve('build/hdvl-sources.zip').toFile().exists()
        def zipFile = new ZipFile(testProjectDir.resolve('build/hdvl-sources.zip').toFile())
        def entries = zipFile.entries().findAll { !it.directory }
        entries.size() == 2
        entries[1].name == 'src/main/sv_headers/exported_header.svh'
    }

    def "can produce archive with exported header in custom location"() {
        testProjectDir.create {
            dir('sv') {
                file('exported_header.svh') << ''
            }
        }

        buildFile << """
        sourceSets.main.svHeaders.srcDirs = ['sv']
        """

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments(':hdvlSourcesArchive')
            .build()

        then:
        testProjectDir.resolve('build/hdvl-sources.zip').toFile().exists()
        def zipFile = new ZipFile(testProjectDir.resolve('build/hdvl-sources.zip').toFile())
        def entries = zipFile.entries().findAll { !it.directory }
        entries.size() == 2
        entries[1].name == 'sv/exported_header.svh'
    }

    def "can publishing metadata for archive"() {
        testProjectDir.create {
            dir('src/main/sv') {
                file('main.sv') << ''
            }
        }

        buildFile.text = """
            plugins {
                id("com.verificationgentleman.gradle.hdvl.systemverilog")
                id("maven-publish")
            }

            group = "org.example"
            version = "1.0.0"
        """

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(testProjectDir.currentPath.toFile())
            .withArguments(':generateMetadataFileForHdvlLibraryPublication')
            .build()

        then:
        def gradleMetadata = testProjectDir.resolve("build/publications/hdvlLibrary/module.json").toFile()
        gradleMetadata.exists()
        JsonNode metadata = new ObjectMapper().readTree(gradleMetadata);

        JsonNode component = metadata.get("component")
        component.get("group").asText() == "org.example"
        component.get("module").asText() == testProjectDir.currentPath.fileName.toString()
        component.get("version").asText() == "1.0.0"

        JsonNode variants = metadata.get("variants")
        variants.size() == 1
        variants[0].get("name").asText() == "hdvlSourcesArchiveElements"
        variants[0].get("attributes").size() == 1
        variants[0].get("attributes").has("com.verificationgentlenan.gradle.hdvl.usage")
        variants[0].get("attributes").get("com.verificationgentlenan.gradle.hdvl.usage").asText() == "HdvlSourcesArchive"
    }

    def "can consume source archive"() {
        File dependencyProjectBuildFile = newStandardProject('dependency-project')
        dependencyProjectBuildFile << """
            plugins {
                id 'maven-publish'
            }

            group = "org.example"
            version = "1.0.0"

            publishing {
                repositories {
                    maven {
                        name = 'dummy'
                        url = layout.buildDirectory.dir('dummy-repo')
                    }
                }
            }
        """

        FunctionalTestRunner.create()
                .withProjectDir(dependencyProjectBuildFile.parentFile)
                .withArguments(':publish')
                .build()

        File mainProjectBuildFile = newStandardProject('main-project')
        mainProjectBuildFile << """
            dependencies {
                compile 'org.example:dependency-project:1.0.0'
            }

            repositories {
                maven {
                    url = layout.projectDirectory.dir('../dependency-project/build/dummy-repo')
                }
            }
        """

        when:
        def result = FunctionalTestRunner.create()
                .withProjectDir(mainProjectBuildFile.parentFile)
                .withDebug(true)
                .withArguments(':genFullXrunArgsFile')
                .build()

        then:
        def lines = new File(mainProjectBuildFile.parentFile, 'build/full_xrun_args.f').text.split("\n")
        def xrunArgsForDependencyProject = new File(lines[0].split(/\s+/)[1])
        Files.lines(xrunArgsForDependencyProject.toPath()).anyMatch { line ->
            line.endsWith 'src/main/sv/dependency-project.sv'
        }
    }

    def "can consume source archive with private include directory"() {
        File dependencyProjectBuildFile = newStandardProject('dependency-project')
        dependencyProjectBuildFile << """
            plugins {
                id 'maven-publish'
            }

            group = "org.example"
            version = "1.0.0"

            publishing {
                repositories {
                    maven {
                        name = 'dummy'
                        url = layout.buildDirectory.dir('dummy-repo')
                    }
                }
            }
        """

        testProjectDir.create {
            dir('dependency-project/src/main/sv') {
                file('dependency-project-private-header.svh') << "dummy"
            }
        }

        FunctionalTestRunner.create()
            .withProjectDir(dependencyProjectBuildFile.parentFile)
            .withArguments(':publish')
            .build()

        File mainProjectBuildFile = newStandardProject('main-project')
        mainProjectBuildFile << """
            dependencies {
                compile 'org.example:dependency-project:1.0.0'
            }

            repositories {
                maven {
                    url = layout.projectDirectory.dir('../dependency-project/build/dummy-repo')
                }
            }
        """

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(mainProjectBuildFile.parentFile)
            .withDebug(true)
            .withArguments(':genFullXrunArgsFile')
            .build()

        then:
        def lines = new File(mainProjectBuildFile.parentFile, 'build/full_xrun_args.f').text.split("\n")
        def xrunArgsForDependencyProject = new File(lines[0].split(/\s+/)[1])
        Files.lines(xrunArgsForDependencyProject.toPath()).anyMatch { line ->
            line.contains('-incdir') && line.endsWith('src/main/sv')
        }
    }

    def "can consume source archive with exported header directory"() {
        File dependencyProjectBuildFile = newStandardProject('dependency-project')
        dependencyProjectBuildFile << """
            plugins {
                id 'maven-publish'
            }

            group = "org.example"
            version = "1.0.0"

            publishing {
                repositories {
                    maven {
                        name = 'dummy'
                        url = layout.buildDirectory.dir('dummy-repo')
                    }
                }
            }
        """

        testProjectDir.create {
            dir('dependency-project/src/main/sv_headers') {
                file('dependency-project-exported-header.svh') << "dummy"
            }
        }

        FunctionalTestRunner.create()
            .withProjectDir(dependencyProjectBuildFile.parentFile)
            .withArguments(':publish')
            .build()

        File mainProjectBuildFile = newStandardProject('main-project')
        mainProjectBuildFile << """
            dependencies {
                compile 'org.example:dependency-project:1.0.0'
            }

            repositories {
                maven {
                    url = layout.projectDirectory.dir('../dependency-project/build/dummy-repo')
                }
            }
        """

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(mainProjectBuildFile.parentFile)
            .withDebug(true)
            .withArguments(':genFullXrunArgsFile')
            .build()

        then:
        def lines = new File(mainProjectBuildFile.parentFile, 'build/full_xrun_args.f').text.split("\n")
        def xrunArgsForDependencyProject = new File(lines[0].split(/\s+/)[1])
        Files.lines(xrunArgsForDependencyProject.toPath()).anyMatch { line ->
            line.contains('-incdir') && line.endsWith('src/main/sv_headers')
        }
    }

    def "can consume source archive with only exported header directory"() {
        File dependencyProjectBuildFile = newStandardProject('dependency-project')
        dependencyProjectBuildFile << """
            plugins {
                id 'maven-publish'
            }

            group = "org.example"
            version = "1.0.0"

            publishing {
                repositories {
                    maven {
                        name = 'dummy'
                        url = layout.buildDirectory.dir('dummy-repo')
                    }
                }
            }
        """

        File dependencyProjectSvDir = new File(dependencyProjectBuildFile.parentFile, 'src/main/sv')
        dependencyProjectSvDir.deleteDir()

        testProjectDir.create {
            dir('dependency-project/src/main/sv_headers') {
                file('dependency-project-exported-header.svh') << "dummy"
            }
        }

        FunctionalTestRunner.create()
            .withProjectDir(dependencyProjectBuildFile.parentFile)
            .withArguments(':publish')
            .build()

        File mainProjectBuildFile = newStandardProject('main-project')
        mainProjectBuildFile << """
            dependencies {
                compile 'org.example:dependency-project:1.0.0'
            }

            repositories {
                maven {
                    url = layout.projectDirectory.dir('../dependency-project/build/dummy-repo')
                }
            }
        """

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(mainProjectBuildFile.parentFile)
            .withDebug(true)
            .withArguments(':genFullXrunArgsFile')
            .build()

        then:
        def lines = new File(mainProjectBuildFile.parentFile, 'build/full_xrun_args.f').text.split("\n")
        def xrunArgsForDependencyProject = new File(lines[0].split(/\s+/)[1])
        Files.lines(xrunArgsForDependencyProject.toPath()).anyMatch { line ->
            line.contains('-incdir') && line.endsWith('src/main/sv_headers')
        }
    }

    def "can publish dependencies for consumed archives"() {
        File dependencyProjectBuildFile = newStandardProject('dependency-project')
        dependencyProjectBuildFile << """
            plugins {
                id 'maven-publish'
            }

            group = "org.example"
            version = "1.0.0"

            publishing {
                repositories {
                    maven {
                        name = 'dummy'
                        url = layout.buildDirectory.dir('dummy-repo')
                    }
                }
            }
        """

        FunctionalTestRunner.create()
            .withProjectDir(dependencyProjectBuildFile.parentFile)
            .withArguments(':publish')
            .build()

        File dependentProjectBuildFile = newStandardProject('dependent-project')
        dependentProjectBuildFile << """
            plugins {
                id 'maven-publish'
            }

            group = "org.example"
            version = "1.0.0"

            dependencies {
                compile 'org.example:dependency-project:1.0.0'
            }

            repositories {
                maven {
                    url = layout.projectDirectory.dir('../dependency-project/build/dummy-repo')
                }
            }
        """

        when:
        def result = FunctionalTestRunner.create()
            .withProjectDir(dependentProjectBuildFile.parentFile)
            .withArguments(':generateMetadataFileForHdvlLibraryPublication')
            .build()

        then:
        def gradleMetadata = new File(dependentProjectBuildFile.parentFile, "build/publications/hdvlLibrary/module.json")
        gradleMetadata.exists()
        JsonNode metadata = new ObjectMapper().readTree(gradleMetadata)
        def dependencies = metadata.get("variants")[0].get("dependencies")
        dependencies != null
        dependencies.size() == 1
        dependencies[0].get('group').asText() == 'org.example'
        dependencies[0].get('module').asText() == 'dependency-project'
        dependencies[0].get('version').get('requires').asText() == '1.0.0'
    }
}
