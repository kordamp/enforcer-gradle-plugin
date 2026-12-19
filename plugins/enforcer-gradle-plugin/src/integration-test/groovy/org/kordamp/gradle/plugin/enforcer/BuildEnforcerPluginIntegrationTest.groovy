/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * Copyright 2020-2026 The author and/or original authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.kordamp.gradle.plugin.enforcer

import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import spock.lang.Specification
import spock.lang.TempDir
import spock.lang.Unroll

import static org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE

class BuildEnforcerPluginIntegrationTest extends Specification {
    @TempDir
    File testProjectDir

    File buildFile
    File settingsFile

    def setup() {
        buildFile = new File(testProjectDir, 'build.gradle')
        buildFile << """
            plugins {
                id 'base'
            }
        """

        settingsFile = new File(testProjectDir, 'settings.gradle')
        settingsFile << """
            buildscript {
                repositories {
                    gradlePluginPortal()
                    flatDir { dirs ${System.getProperty('jars.dir')} }
                }
                dependencies {
                    classpath "org.kordamp.gradle:enforcer-api:${System.getProperty('project.version')}"
                    classpath "org.kordamp.gradle:enforcer-rules:${System.getProperty('project.version')}"
                    classpath "org.kordamp.gradle:enforcer-gradle-plugin:${System.getProperty('project.version')}"
                    classpath "org.kordamp.gradle:enforcer-gradle-plugin-tests:${System.getProperty('project.version')}"    
                    classpath "org.apache.commons:commons-lang3:${System.getProperty('commonsLang3Version')}"
                    classpath "commons-codec:commons-codec:${System.getProperty('commonsCodecVersion')}"
                    classpath "org.apache.maven:maven-artifact:${System.getProperty('mavenVersion')}"
                    classpath "kr.motd.maven:os-maven-plugin:${System.getProperty('osMavenPluginVersion')}"
                }
            }
            println "GRADLE_VERSION=\${gradle.gradleVersion}"
            apply plugin: 'org.kordamp.gradle.enforcer'
        """
    }

    @Unroll
    def "Can disable all enforcer rules with Gradle #gradleVersion.version"() {
        given:
        settingsFile << """
            enforce {
                enabled = false
                rule(enforcer.rules.AlwaysFail)
                allprojects {
                    rule(enforcer.rules.AlwaysFail)
                }
            }
        """

        when:
        BuildResult result = GradleRunner.create()
            .withGradleVersion(gradleVersion.version)
            .withProjectDir(testProjectDir)
            .withArguments('clean')
            .withPluginClasspath()
            .build()

        then:
        result.output.contains("GRADLE_VERSION=${gradleVersion.version}")
        result.task(':clean').outcome == UP_TO_DATE

        where:
        gradleVersion << SupportedGradleVersion.values()
    }

    @Unroll
    def "Can disable a single enforcer rule with Gradle #gradleVersion.version"() {
        given:
        settingsFile << """
            enforce {
                rule(enforcer.rules.AlwaysFail) { r ->
                    r.enabled = false
                }
            }
        """

        when:
        BuildResult result = GradleRunner.create()
            .withGradleVersion(gradleVersion.version)
            .withProjectDir(testProjectDir)
            .withArguments('clean')
            .withPluginClasspath()
            .build()

        then:
        result.output.contains("GRADLE_VERSION=${gradleVersion.version}")
        result.task(':clean').outcome == UP_TO_DATE

        where:
        gradleVersion << SupportedGradleVersion.values()
    }

    @Unroll
    def "Can fail a build with Gradle #gradleVersion.version"() {
        given:
        settingsFile << """
            enforce {
                rule(enforcer.rules.AlwaysFail)
            }
        """

        when:
        BuildResult result = GradleRunner.create()
            .withGradleVersion(gradleVersion.version)
            .withProjectDir(testProjectDir)
            .withArguments('clean')
            .withPluginClasspath()
            .buildAndFail()

        then:
        result.output.contains("GRADLE_VERSION=${gradleVersion.version}")
        result.output.contains("[BEFORE_BUILD] An Enforcer rule has failed")
        result.output.contains("Enforcer rule 'enforcer.rules.AlwaysFail' was triggered.")

        where:
        gradleVersion << SupportedGradleVersion.values()
    }

    @Unroll
    def "Can fail a build fast with Gradle #gradleVersion.version"() {
        given:
        settingsFile << """
            enforce {
                failFast = true
                rule(enforcer.rules.AlwaysFail)
                rule(org.kordamp.gradle.plugin.enforcer.Fail)
            }
        """

        when:
        BuildResult result = GradleRunner.create()
            .withGradleVersion(gradleVersion.version)
            .withProjectDir(testProjectDir)
            .withArguments('clean')
            .withPluginClasspath()
            .buildAndFail()

        then:
        result.output.contains("GRADLE_VERSION=${gradleVersion.version}")
        result.output.contains("[BEFORE_BUILD] An Enforcer rule has failed")
        result.output.contains("Enforcer rule 'enforcer.rules.AlwaysFail' was triggered.")

        where:
        gradleVersion << SupportedGradleVersion.values()
    }

    @Unroll
    def "Can fail multiple rules in the same phase with Gradle #gradleVersion.version"() {
        given:
        settingsFile << """
            enforce {
                failFast = false
                rule(enforcer.rules.AlwaysFail)
                rule(org.kordamp.gradle.plugin.enforcer.Fail)
            }
        """

        when:
        BuildResult result = GradleRunner.create()
            .withGradleVersion(gradleVersion.version)
            .withProjectDir(testProjectDir)
            .withArguments('clean')
            .withPluginClasspath()
            .buildAndFail()

        then:
        result.output.contains("GRADLE_VERSION=${gradleVersion.version}")
        result.output.contains('[BEFORE_BUILD] 2 Enforcer rules have failed')
        result.output.contains("Enforcer rule 'enforcer.rules.AlwaysFail' was triggered.")
        result.output.contains("Enforcer rule 'org.kordamp.gradle.plugin.enforcer.Fail' was triggered.")

        where:
        gradleVersion << SupportedGradleVersion.values()
    }

    @Unroll
    def "Verify rule phase configuration with Gradle #gradleVersion.version"() {
        given:
        settingsFile << """
            enforce {
                rule(enforcer.rules.BanDuplicateClasses) { r ->
                    r.phases = ['BEFORE_PROJECT']
                }
            }
        """

        when:
        BuildResult result = GradleRunner.create()
            .withGradleVersion(gradleVersion.version)
            .withProjectDir(testProjectDir)
            .withArguments('clean')
            .withPluginClasspath()
            .buildAndFail()

        then:
        result.output.contains("GRADLE_VERSION=${gradleVersion.version}")
        result.output.contains("[BEFORE_BUILD] An Enforcer rule has failed")
        result.output.contains("Enforcer rule 'enforcer.rules.BanDuplicateClasses' was triggered.")

        where:
        gradleVersion << SupportedGradleVersion.values()
    }
}
