/*
 Copyright 2008-2010 Gephi
 Authors : Mathieu Bastian <mathieu.bastian@gephi.org>
 Website : http://www.gephi.org

 This file is part of Gephi.

 DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS HEADER.

 Copyright 2011 Gephi Consortium. All rights reserved.

 The contents of this file are subject to the terms of either the GNU
 General Public License Version 3 only ("GPL") or the Common
 Development and Distribution License("CDDL") (collectively, the
 "License"). You may not use this file except in compliance with the
 License. You can obtain a copy of the License at
 http://gephi.org/about/legal/license-notice/
 or /cddl-1.0.txt and /gpl-3.0.txt. See the License for the
 specific language governing permissions and limitations under the
 License.  When distributing the software, include this License Header
 Notice in each file and include the License files at
 /cddl-1.0.txt and /gpl-3.0.txt. If applicable, add the following below the
 License Header, with the fields enclosed by brackets [] replaced by
 your own identifying information:
 "Portions Copyrighted [year] [name of copyright owner]"

 If you wish your version of this file to be governed by only the CDDL
 or only the GPL Version 3, indicate your decision by adding
 "[Contributor] elects to include this software in this distribution
 under the [CDDL or GPL Version 3] license." If you do not indicate a
 single choice of license, a recipient has the option to distribute
 your version of this file under either the CDDL, the GPL Version 3 or
 to extend the choice of license to its licensees as provided above.
 However, if you add GPL Version 3 code and therefore, elected the GPL
 Version 3 license, then the option applies only if the new code is
 made subject to such option by the copyright holder.

 Contributor(s):

 Portions Copyrighted 2011 Gephi Consortium.
 */

package org.gephi.project.io;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;
import org.gephi.project.api.GephiFormatException;
import org.gephi.project.api.Project;
import org.gephi.project.api.Workspace;
import org.gephi.project.impl.WorkspaceProviderImpl;
import org.gephi.project.spi.WorkspaceBytesPersistenceProvider;
import org.gephi.project.spi.WorkspacePersistenceProvider;
import org.gephi.project.spi.WorkspaceXMLPersistenceProvider;
import org.gephi.utils.longtask.spi.LongTask;
import org.gephi.utils.progress.Progress;
import org.gephi.utils.progress.ProgressTicket;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.FileUtil;
import org.openide.util.NbBundle;
import org.openide.util.NbPreferences;

/**
 * @author Mathieu Bastian
 */
public class SaveTask implements LongTask {

    private static final String ZIP_LEVEL_PREFERENCE = "ProjectIO_Save_ZipLevel_0_TO_9";
    private final File file;
    private final Project project;
    private volatile boolean cancel = false;
    private ProgressTicket progressTicket;

    public SaveTask(Project project, File file) {
        this.project = project;
        this.file = file;
    }

    public static XMLStreamWriter newXMLWriter(OutputStream outputStream) throws XMLStreamException {
        XMLOutputFactory outputFactory = XMLOutputFactory.newInstance();
        outputFactory.setProperty("javax.xml.stream.isRepairingNamespaces", Boolean.FALSE);
        return new Xml10FilterStreamWriter(outputFactory.createXMLStreamWriter(outputStream, "UTF-8"));
    }

    private static String getFileExtension(File file) {
        String name = file.getName();
        try {
            return name.substring(name.lastIndexOf(".") + 1);
        } catch (Exception e) {
            return "";
        }
    }

    private static String getFileNameWithoutExt(File file) {
        String fileName = file.getName();
        int pos = fileName.lastIndexOf(".");
        if (pos > 0) {
            fileName = fileName.substring(0, pos);
        }
        return fileName;
    }

    public boolean run() {
        Progress.start(progressTicket);
        Progress.setDisplayName(progressTicket, NbBundle.getMessage(SaveTask.class, "SaveTask.name"));

        //Always write to a temporary file, next to the destination when possible, and only move it over the
        //destination once the content is fully written. This guarantees the destination file is never truncated
        //or left empty if the save is interrupted (crash, cancel, disk full, cloud-sync locking, ...).
        File writeFile = new File(file.getParent(), file.getName() + "_temp" + System.currentTimeMillis());
        boolean systemTemp = false;
        boolean moveFailed = false;
        try {
            FileOutputStream outputStream = null;
            ZipOutputStream zipOut = null;
            BufferedOutputStream bos = null;
            DataOutputStream dos = null;
            try {
                //Stream
                int zipLevel = NbPreferences.forModule(SaveTask.class).getInt(ZIP_LEVEL_PREFERENCE, 3);
                try {
                    outputStream = newOutputStream(writeFile);
                } catch (FileNotFoundException siblingEx) {
                    File folder = file.getAbsoluteFile().getParentFile();
                    if (!folder.isDirectory() || !Files.isWritable(folder.toPath())) {
                        GephiFormatException folderEx = new GephiFormatException(
                            NbBundle.getMessage(SaveTask.class, "SaveTask.folderNotWritable", folder.getAbsolutePath(),
                                siblingEx.getLocalizedMessage()));
                        folderEx.initCause(siblingEx);
                        throw folderEx;
                    }
                    //Creating a new file next to the destination can be refused even though the folder is writable
                    //(cloud-sync placeholder, antivirus, ...), the system temp folder is then used instead
                    writeFile = newSystemTempFile();
                    systemTemp = true;
                    outputStream = newOutputStream(writeFile);
                }
                zipOut = new ZipOutputStream(outputStream);
                zipOut.setLevel(zipLevel);
                bos = new BufferedOutputStream(zipOut);
                dos = new DataOutputStream(bos);

                //Providers and workspace
                Collection<WorkspacePersistenceProvider> providers = PersistenceProviderUtils.getPersistenceProviders();
                Workspace[] workspaces = project.getLookup().lookup(WorkspaceProviderImpl.class).getWorkspaces();

                //Setup progress
                Progress.switchToDeterminate(progressTicket, 1 + (1 + providers.size()) * workspaces.length);

                //Write Project
                writeProject(dos, zipOut);
                Progress.progress(progressTicket);

                //Write Workspace files
                for (Workspace ws : workspaces) {
                    writeWorkspace(ws, dos, zipOut);
                    Progress.progress(progressTicket);

                    for (WorkspacePersistenceProvider provider : providers) {
                        if (provider instanceof WorkspaceXMLPersistenceProvider) {
                            writeWorkspaceChildrenXML(ws, (WorkspaceXMLPersistenceProvider) provider, dos, zipOut);
                        } else if (provider instanceof WorkspaceBytesPersistenceProvider) {
                            writeWorkspaceChildrenBytes(ws, (WorkspaceBytesPersistenceProvider) provider, dos, zipOut);
                        }

                        Progress.progress(progressTicket);
                        if (cancel) {
                            break;
                        }
                    }
                    if (cancel) {
                        break;
                    }
                }
                Progress.switchToIndeterminate(progressTicket);

                zipOut.finish();
                //Closed here and not only quietly below: a write error can be reported by close() alone (network
                //shares and cloud-synced folders do), and it must fail the save before the file is moved over the
                //destination
                dos.close();
            } finally {
                if (dos != null) {
                    try {
                        dos.close();
                    } catch (IOException ex1) {
                    }
                }
                if (bos != null) {
                    try {
                        bos.close();
                    } catch (IOException ex1) {
                    }
                }
                if (zipOut != null) {
                    try {
                        zipOut.close();
                    } catch (IOException ex1) {
                    }
                }
                if (outputStream != null) {
                    try {
                        outputStream.close();
                    } catch (IOException ex1) {
                    }
                }
            }
            Progress.finish(progressTicket);

            //Rename file
            if (!cancel) {
                try {
                    if (!systemTemp) {
                        Files.move(writeFile.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    } else if (file.exists()) {
                        //A move that isn't atomic deletes the destination before moving, in a folder that already
                        //refused a new file. The previous file is therefore replaced atomically or left untouched,
                        //which across volumes means the move fails and the temporary file is kept.
                        Files.move(writeFile.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING);
                    } else {
                        Files.move(writeFile.toPath(), file.toPath());
                    }
                } catch (IOException moveEx) {
                    //The project is entirely written, the temporary file is the only copy of it left and is
                    //therefore preserved so the user can recover it manually
                    moveFailed = true;
                    if (writeFile.exists()) {
                        GephiFormatException recoverable = new GephiFormatException(
                            NbBundle.getMessage(SaveTask.class, "SaveTask.moveFailed", writeFile.getAbsolutePath(),
                                moveEx.getLocalizedMessage()));
                        recoverable.initCause(moveEx);
                        throw recoverable;
                    }
                    throw moveEx;
                }
            }
        } catch (Exception ex) {
            if (ex instanceof GephiFormatException) {
                throw (GephiFormatException) ex;
            }
            throw new GephiFormatException(SaveTask.class, ex);
        } finally {
            //Leftover temporary file, either because the save was cancelled or failed. It's deliberately kept when
            //the move itself failed, as it then holds the only copy of the fully written project.
            if (!moveFailed && writeFile.exists()) {
                FileObject tempFileObject = FileUtil.toFileObject(writeFile);
                if (tempFileObject != null) {
                    try {
                        tempFileObject.delete();
                    } catch (IOException ex) {
                    }
                }
            }
        }

        return !cancel;
    }

    FileOutputStream newOutputStream(File writeFile) throws FileNotFoundException {
        return new FileOutputStream(writeFile);
    }

    File newSystemTempFile() throws IOException {
        return Files.createTempFile(file.getName() + "_temp", null).toFile();
    }

    private void writeProject(OutputStream outputStream, ZipOutputStream zipOut) throws Exception {
        XMLStreamWriter writer = null;

        //Write Project file
        zipOut.putNextEntry(new ZipEntry("Project_xml"));
        try {
            writer = newXMLWriter(outputStream);
            GephiWriter.writeProject(writer, project);
        } finally {
            if (writer != null) {
                writer.close();
            }
        }

        //Close Project file
        zipOut.closeEntry();
    }

    private void writeWorkspace(Workspace workspace, OutputStream outputStream, ZipOutputStream zipOut)
        throws Exception {
        //Write Project file
        zipOut.putNextEntry(new ZipEntry("Workspace_" + workspace.getId() + "_xml"));

        XMLStreamWriter writer = null;
        try {
            //Create Writer and write project
            writer = newXMLWriter(outputStream);
            GephiWriter.writeWorkspace(writer, workspace);
        } finally {
            if (writer != null) {
                writer.close();
            }
        }

        //Close Project file
        zipOut.closeEntry();
    }

    private void writeWorkspaceChildrenXML(Workspace workspace, WorkspaceXMLPersistenceProvider persistenceProvider,
                                           OutputStream outputStream, ZipOutputStream zipOut) throws Exception {
        String identifier = persistenceProvider.getIdentifier();

        //Write Project file
        zipOut.putNextEntry(new ZipEntry("Workspace_" + workspace.getId() + "_" + identifier + "_xml"));

        XMLStreamWriter writer = null;
        try {
            //Create Writer and write project
            writer = newXMLWriter(outputStream);
            GephiWriter.writeWorkspaceChildren(writer, workspace, persistenceProvider);
        } finally {
            if (writer != null) {
                writer.close();
            }
        }

        //Close Project file
        zipOut.closeEntry();
    }

    private void writeWorkspaceChildrenBytes(Workspace workspace, WorkspaceBytesPersistenceProvider persistenceProvider,
                                             DataOutputStream outputStream, ZipOutputStream zipOut) throws Exception {
        String identifier = persistenceProvider.getIdentifier();

        //Write Project file
        zipOut.putNextEntry(new ZipEntry("Workspace_" + workspace.getId() + "_" + identifier + "_bytes"));

        persistenceProvider.writeBytes(outputStream, workspace);

        outputStream.flush();

        //Close Project file
        zipOut.closeEntry();
    }

    @Override
    public boolean cancel() {
        cancel = true;
        return true;
    }

    @Override
    public void setProgressTicket(ProgressTicket progressTicket) {
        this.progressTicket = progressTicket;
    }
}
