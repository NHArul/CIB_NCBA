package com.simplifyqa.codeeditor;

import com.azure.core.credential.TokenCredential;
import com.azure.identity.ClientSecretCredential;
import com.azure.identity.ClientSecretCredentialBuilder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jcraft.jsch.ChannelShell;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;
import com.microsoft.graph.authentication.IAuthenticationProvider;
import com.microsoft.graph.authentication.TokenCredentialAuthProvider;
import com.microsoft.graph.models.Attachment;
import com.microsoft.graph.models.FileAttachment;
import com.microsoft.graph.models.Message;
import com.microsoft.graph.requests.AttachmentCollectionPage;
import com.microsoft.graph.requests.AttachmentCollectionRequest;
import com.microsoft.graph.requests.GraphServiceClient;
import com.microsoft.graph.requests.MessageCollectionPage;
import com.microsoft.graph.requests.MessageCollectionRequest;
import com.simplifyqa.abstraction.driver.IQAWebDriver;
import com.simplifyqa.andoidabstract.driver.IQAAndroidDriver;
import com.simplifyqa.apiabstract.IQAApiDriver;
import com.simplifyqa.iosabstract.driver.IQAiOSDriver;
import com.simplifyqa.pluginbase.argument.IArgument;
import com.simplifyqa.pluginbase.codeeditor.annotations.AutoInjectAndroidDriver;
import com.simplifyqa.pluginbase.codeeditor.annotations.AutoInjectApiDriver;
import com.simplifyqa.pluginbase.codeeditor.annotations.AutoInjectCurrentObject;
import com.simplifyqa.pluginbase.codeeditor.annotations.AutoInjectExecutionLogger;
import com.simplifyqa.pluginbase.codeeditor.annotations.AutoInjectIOSDriver;
import com.simplifyqa.pluginbase.codeeditor.annotations.AutoInjectWebDriver;
import com.simplifyqa.pluginbase.codeeditor.annotations.SyncAction;
import com.simplifyqa.pluginbase.common.enums.ExecutionMode;
import com.simplifyqa.pluginbase.common.enums.TechnologyType;
import com.simplifyqa.pluginbase.common.models.Attribute;
import com.simplifyqa.pluginbase.common.models.SqaObject;
import com.simplifyqa.pluginbase.plugin.annotations.ObjectTemplate;
import com.simplifyqa.pluginbase.plugin.execution.IExecutionLogReporter;
import com.simplifyqa.web.base.search.FindBy;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.CopyOption;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import okhttp3.Request;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.json.JSONObject;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.Color;
import java.math.BigDecimal;

public class SampleClass {
  @AutoInjectAndroidDriver
  private IQAAndroidDriver androidDriver;

  @AutoInjectApiDriver
  private IQAApiDriver apiDriver;

  @AutoInjectIOSDriver
  private IQAiOSDriver iOsDriver;

  @AutoInjectWebDriver
  private IQAWebDriver webDriver;

  private static final Logger log = Logger.getLogger(SampleClass.class.getName());

  @AutoInjectCurrentObject
  private SqaObject currentStepObject;

  @AutoInjectExecutionLogger
  private IExecutionLogReporter logReporter;

  public String getObjectProperty(String name) {
    try {
      List<Attribute> attributes = this.currentStepObject.attributes();
      for (Attribute attribute : attributes) {
        if (attribute.name().equalsIgnoreCase(name))
          return attribute.value();
      }
    } catch (Exception e) {
      this.webDriver.getExecutionLogReporter().error(e.toString());
    }
    return null;
  }

  @SyncAction(uniqueId = "rename-file", groupName = "Generic", objectTemplate = @ObjectTemplate(name = TechnologyType.WEB, description = "This action is used to rename a file and store the updated path"), objectRequired = false)
  public boolean renameFile(IArgument filepath) {

    Path originalPath = Paths.get(filepath.getValue());

    if (!Files.exists(originalPath)) {
      System.out.println("File does not exist: " + filepath.getValue());
      return false;
    }

    String name = originalPath.getFileName().toString();
    int dotIndex = name.lastIndexOf('.');
    String baseName = (dotIndex == -1) ? name : name.substring(0, dotIndex);
    String extension = (dotIndex == -1) ? "" : name.substring(dotIndex);

    String randomSuffix = "_" + UUID.randomUUID().toString().substring(0, 8);
    String newFileName = baseName + randomSuffix + extension;

    Path newPath = originalPath.resolveSibling(newFileName);

    try {
      Files.move(originalPath, newPath, StandardCopyOption.REPLACE_EXISTING);
      filepath.updateValue(newPath.toAbsolutePath().toString());
      return true;
    } catch (IOException e) {
      webDriver.getExecutionLogReporter().error(e.toString());
      return false;
    }
  }

  @SyncAction(uniqueId = "update-sheet", groupName = "Generic", objectTemplate = @ObjectTemplate(name = TechnologyType.WEB, description = "This action is used to Update Cell Values for XLSX, CSV and Comma Seperated Text"), objectRequired = false)
  public boolean updateSheet(String filePath, String cellOrRange, String value) {
    try {
      String lowerPath = filePath.toLowerCase();
      if (lowerPath.endsWith(".xlsx"))
        return updateExcel(filePath, cellOrRange, value);
      if (lowerPath.endsWith(".csv") || lowerPath.endsWith(".txt"))
        return updateCsv(filePath, cellOrRange, value);
      throw new IllegalArgumentException("Unsupported file type");
    } catch (Exception e) {
      this.webDriver.getExecutionLogReporter().error(e.toString());
      return false;
    }
  }

  private boolean updateExcel(String filePath, String cellOrRange, String value) throws IOException {
    FileInputStream fis = new FileInputStream(filePath);
    try {
      XSSFWorkbook xSSFWorkbook = new XSSFWorkbook(fis);
      try {
        Sheet sheet;
        if (xSSFWorkbook.getNumberOfSheets() > 0) {
          sheet = xSSFWorkbook.getSheetAt(0);
        } else {
          sheet = xSSFWorkbook.createSheet();
        }
        applyUpdate(sheet, cellOrRange, value);
        FileOutputStream fos = new FileOutputStream(filePath);
        try {
          xSSFWorkbook.write(fos);
          fos.close();
        } catch (Throwable throwable) {
          try {
            fos.close();
          } catch (Throwable throwable1) {
            throwable.addSuppressed(throwable1);
          }
          throw throwable;
        }
        xSSFWorkbook.close();
      } catch (Throwable throwable) {
        try {
          xSSFWorkbook.close();
        } catch (Throwable throwable1) {
          throwable.addSuppressed(throwable1);
        }
        throw throwable;
      }
      fis.close();
    } catch (Throwable throwable) {
      try {
        fis.close();
      } catch (Throwable throwable1) {
        throwable.addSuppressed(throwable1);
      }
      throw throwable;
    }
    return true;
  }

  private boolean updateCsv(String filePath, String cellOrRange, String value) throws IOException {
    List<String[]> rows = (List) new ArrayList<>();
    BufferedReader br = new BufferedReader(new FileReader(filePath));
    try {
      String line;
      while ((line = br.readLine()) != null)
        rows.add(line.split(",", -1));
      br.close();
    } catch (Throwable throwable) {
      try {
        br.close();
      } catch (Throwable throwable1) {
        throwable.addSuppressed(throwable1);
      }
      throw throwable;
    }
    applyUpdate(rows, cellOrRange, value);
    BufferedWriter bw = new BufferedWriter(new FileWriter(filePath));
    try {
      for (String[] row : rows) {
        bw.write(String.join(",", (CharSequence[]) row));
        bw.newLine();
      }
      bw.close();
    } catch (Throwable throwable) {
      try {
        bw.close();
      } catch (Throwable throwable1) {
        throwable.addSuppressed(throwable1);
      }
      throw throwable;
    }
    return true;
  }

  private void applyUpdate(Object target, String cellOrRange, String value) {
    cellOrRange = cellOrRange.trim();
    String[] parts = cellOrRange.split(":");
    int[] start = cellToIndex(parts[0].trim());
    int[] end = (parts.length == 2) ? cellToIndex(parts[1].trim()) : start;
    if (target instanceof Sheet) {
      Sheet sheet = (Sheet) target;
      for (int r = start[0]; r <= end[0]; r++) {
        Row row = sheet.getRow(r);
        if (row == null)
          row = sheet.createRow(r);
        for (int c = start[1]; c <= end[1]; c++) {
          Cell cell = row.getCell(c);
          if (cell == null)
            cell = row.createCell(c);
          cell.setCellValue(value);
        }
      }
    } else if (target instanceof List) {
      List<String[]> rows = (List<String[]>) target;
      for (int r = start[0]; r <= end[0]; r++) {
        while (rows.size() <= r)
          rows.add(new String[end[1] + 1]);
        String[] row = rows.get(r);
        if (row.length <= end[1]) {
          row = Arrays.<String>copyOf(row, end[1] + 1);
          rows.set(r, row);
        }
        for (int c = start[1]; c <= end[1]; c++)
          row[c] = value;
      }
    }
  }

  private int[] cellToIndex(String cellRef) {
    cellRef = cellRef.toUpperCase();
    int col = 0;
    int i = 0;
    while (i < cellRef.length() && Character.isLetter(cellRef.charAt(i))) {
      col = col * 26 + cellRef.charAt(i) - 65 + 1;
      i++;
    }
    int row = Integer.parseInt(cellRef.substring(i)) - 1;
    return new int[] { row, col - 1 };
  }

  @SyncAction(uniqueId = "get-iteration-row", groupName = "Generic", objectTemplate = @ObjectTemplate(name = TechnologyType.WEB, description = "This action is used to get the iteration row using unique field"), objectRequired = false)
  public boolean getIterationRow(String creditNarration, String field, IArgument iteration) {
    try {
      int i = 2;
      for (; i <= this.webDriver.findElements(FindBy.xpath("(//tr)//td[@data-label='Credit Narration']"))
          .size() + 1; i++) {
        if (this.webDriver.findElement(FindBy.xpath("(//tr)[" + i + "]//td[@data-label='" + field + "']"))
            .getText().equals(creditNarration)) {
          iteration.updateValue("" + i);
          return true;
        }
      }
      return false;
    } catch (Exception e) {
      this.webDriver.getExecutionLogReporter().error(e.toString());
      return false;
    }
  }

  public boolean getRowNumberByFtxAndType(String filePath, String ftxNumber, String type, IArgument runtime) {

    int rowNumber = 0;
    String previousLine = "";

    try (BufferedReader br = new BufferedReader(new FileReader(filePath))) {

      String currentLine;

      while ((currentLine = br.readLine()) != null) {
        rowNumber++;

        String trimmedCurrent = currentLine.trim();

        // Check if this line contains FTX
        if (trimmedCurrent.toLowerCase().contains(ftxNumber.toLowerCase())) {

          String trimmedPrevious = previousLine.trim().toLowerCase();
          String searchType = type.toLowerCase();

          // If searching for charge
          if (searchType.contains("charge") && trimmedPrevious.contains("charge")) {
            runtime.updateValue("" + (rowNumber - 1));
            return true;
          }

          // If searching for transfer
          if (searchType.contains("transfer") && trimmedPrevious.contains("transfer")) {
            runtime.updateValue("" + (rowNumber - 1));
            return true;
          }
        }

        previousLine = currentLine;
      }

    } catch (IOException e) {
      e.printStackTrace();
    }

    runtime.updateValue("-1");
    return false; // Not found
  }

  @SyncAction(uniqueId = "replace-string-in-file", groupName = "Generic", objectTemplate = @ObjectTemplate(name = TechnologyType.GENERIC, description = "This action replace string in a file"), objectRequired = false)
  public boolean replaceStringInFile(String filePath, String target, String replacement) {
    try {
      Path path = Path.of(filePath, new String[0]);
      String content = Files.readString(path, StandardCharsets.UTF_8);
      content = content.replaceAll(target, replacement);
      Files.writeString(path, content, StandardCharsets.UTF_8,
          new OpenOption[] { StandardOpenOption.TRUNCATE_EXISTING });
      return true;
    } catch (Exception e) {
      this.webDriver.getExecutionLogReporter().error(e.toString());
      return false;
    }
  }

  private static String T24_HOST = "10.4.115.54";

  private static String T24_USER = "t24mig";

  private static String T24_PASSWORD = "Maxfactor@123";

  private static final ObjectMapper T24_MAPPER = new ObjectMapper();

  private static final String T24_PAYMENT_JSON = "{\"internationalDraft\": \"CBA.CIB.FOREIGN\",\"bankerCheque\": \"CBA.CIB.LOCAL\",\"pettyCash\": \"CIB.IN.FT.OTC\",\"fundTransferEFT\": \"CIB.INP.DOM.EFT\",\"fundTransferRTGS\": \"CIB.CBA.CORP.INP.RTGS\",\"helb\": \"CIB.IN.FT.HELB\",\"internationalFundTraransfer\": \"CIB.IN.FT\",\"mshwari\": \"NCBA.CIB.MSHWAR\",}";

  private Map<String, Object[]> dataMap;

  private static String getT24CbaId(String key) {
    try {
      JsonNode node = T24_MAPPER.readTree(
          "{\"internationalDraft\": \"CBA.CIB.FOREIGN\",\"bankerCheque\": \"CBA.CIB.LOCAL\",\"pettyCash\": \"CIB.IN.FT.OTC\",\"fundTransferEFT\": \"CIB.INP.DOM.EFT\",\"fundTransferRTGS\": \"CIB.CBA.CORP.INP.RTGS\",\"helb\": \"CIB.IN.FT.HELB\",\"internationalFundTraransfer\": \"CIB.IN.FT\",\"mshwari\": \"NCBA.CIB.MSHWAR\",}");
      JsonNode valueNode = node.get(key);
      if (valueNode != null && !valueNode.isNull())
        return valueNode.asText();
    } catch (Exception e) {
      e.printStackTrace();
    }
    return null;
  }

  @SyncAction(uniqueId = "wait-until-ft", groupName = "Generic", objectTemplate = @ObjectTemplate(name = TechnologyType.WEB, description = "This action is used to wait and fetch"), objectRequired = false)
  public boolean waitUntilFt(String Payment, String reference, String coutry, IArgument response) {
    try {
      fetchFT(Payment, reference, coutry, response);
      for (int i = 0; i < 20; i++) {
        if (response.getValue().contains("RECORD MISSING")
            || response.getValue().contains("No transaction line found")) {
          Thread.sleep(10000L);
        } else {
          return true;
        }
      }
      return false;
    } catch (Exception e) {
      return false;
    }
  }

  private static String sendOFS(String ofsCommand, String country) {
    StringBuilder response = new StringBuilder();
    try {
      String T24_HOST = "";
      String T24_USER = "";
      String T24_PASSWORD = "";
      if (country.equalsIgnoreCase("kenya")) {
        T24_HOST = "10.4.115.54";
        T24_USER = "t24mig";
        T24_PASSWORD = "Electrob@123";
      } else if (country.equalsIgnoreCase("uganda")) {
        T24_HOST = "172.31.67.98";
        T24_USER = "t24dev";
        T24_PASSWORD = "Kenya789";
      } else if (country.equalsIgnoreCase("tanzania")) {
        T24_HOST = "10.10.21.64";
        T24_USER = "t24dev";
        T24_PASSWORD = "Kenya@1234";
      } else if (country.equalsIgnoreCase("rwanda")) {
        T24_HOST = "172.31.85.210";
        T24_USER = "t24dev";
        T24_PASSWORD = "Kenya1234";
      }
      JSch jsch = new JSch();
      Session session = jsch.getSession(T24_USER, T24_HOST, 22);
      session.setPassword(T24_PASSWORD);
      session.setConfig("StrictHostKeyChecking", "no");
      session.connect(30000);
      ChannelShell channel = (ChannelShell) session.openChannel("shell");
      InputStream input = channel.getInputStream();
      OutputStream output = channel.getOutputStream();
      channel.connect();
      PrintWriter writer = new PrintWriter(output, true);
      BufferedReader reader = new BufferedReader(new InputStreamReader(input));
      Thread.sleep(2000L);
      writer.println("N");
      Thread.sleep(2000L);
      writer.println("tSS NCBA.POST");
      Thread.sleep(2000L);
      writer.println(ofsCommand);
      writer.flush();
      Thread.sleep(10000L);
      String line;
      while (reader.ready() && (line = reader.readLine()) != null)
        response.append(line).append("\n");
      channel.disconnect();
      session.disconnect();
    } catch (Exception e) {
      e.printStackTrace();
    }
    return response.toString();
  }

  private static JSONObject transformToJson(String t24Output) {
    JSONObject resultJson = new JSONObject();
    String[] lines = t24Output.split("\\r?\\n");
    StringBuilder transactionLine = new StringBuilder();
    boolean transactionStarted = false;
    for (String line : lines) {
      line = line.trim();
      if (line.startsWith("FUNDS.TRANSFER") || line.startsWith("ACCOUNT") || line.startsWith("FX")) {
        transactionLine.setLength(0);
        transactionLine.append(line);
        transactionStarted = true;
      } else if (transactionStarted) {
        if (line.isEmpty() || line.startsWith("jsh") || line.startsWith("<tSS"))
          break;
        transactionLine.append(",").append(line);
      }
    }
    if (transactionLine.length() == 0) {
      resultJson.put("error", "No transaction line found");
      return resultJson;
    }
    String[] parts = transactionLine.toString().split(",(?=(?:[^\"]*\"[^\"]*\")*[^\"]*$)");
    resultJson.put("transaction_type", parts[0].trim());
    if (parts.length > 1)
      resultJson.put("system", parts[1].trim());
    if (parts.length > 2)
      resultJson.put("process_path", parts[2].trim());
    if (parts.length > 3)
      resultJson.put("reference", parts[3].trim());
    JSONObject details = new JSONObject();
    for (int i = 4; i < parts.length; i++) {
      String part = parts[i].trim();
      if (part.contains("=")) {
        String[] kv = part.split("=", 2);
        String key = kv[0].trim().replaceAll("(:\\d+:\\d+)$", "");
        String value = kv[1].trim();
        details.put(key, parseT24Value(value));
      }
    }
    resultJson.put("details", details);
    return resultJson;
  }

  private static Object parseT24Value(String value) {
    try {
      if (value.matches("^[A-Z]{3}-?\\d*\\.?\\d+$")) {
        String numeric = value.substring(3);
        if (numeric.contains("."))
          return Double.valueOf(Double.parseDouble(numeric));
        return Long.valueOf(Long.parseLong(numeric));
      }
      if (value.matches("-?\\d+"))
        return Long.valueOf(Long.parseLong(value));
      if (value.matches("-?\\d*\\.\\d+"))
        return Double.valueOf(Double.parseDouble(value));
    } catch (NumberFormatException numberFormatException) {
    }
    return value;
  }

  @SyncAction(uniqueId = "t24-cib-getT24PaymentCode", groupName = "T24 Banking Operations", description = "Get the T24 CBA ID for a given payment type (internationalDraft / bankerCheque)", objectTemplate = @ObjectTemplate(name = TechnologyType.GENERIC, description = "This action belongs to GENERIC"), objectRequired = false)
  public boolean getT24PaymentCode(String paymentType, IArgument cbaId) {
    try {
      String id = getT24CbaId(paymentType);
      if (id == null) {
        this.webDriver.getExecutionLogReporter().error("Unknown payment type: " + paymentType);
        return false;
      }
      cbaId.updateValue(id);
      this.webDriver.getExecutionLogReporter().info("CBA ID for [" + paymentType + "]: " + id);
      return true;
    } catch (Exception e) {
      this.webDriver.getExecutionLogReporter().error(e.toString());
      return false;
    }
  }

  @SyncAction(uniqueId = "t24-cib-fetchFT", groupName = "T24 Banking Operations", description = "Submit a Funds Transfer in T24 and store the parsed JSON response", objectTemplate = @ObjectTemplate(name = TechnologyType.GENERIC, description = "This action belongs to GENERIC"), objectRequired = false)
  public boolean fetchFT(String paymentType, String coreRef, String country, IArgument responseJson) {
    try {
      String compcode = "KE0010001";
      if (country.equalsIgnoreCase("kenya")) {
        compcode = "KE0010001";
      } else if (country.equalsIgnoreCase("uganda")) {
        compcode = "UG0010001";
      } else if (country.equalsIgnoreCase("tanzania")) {
        compcode = "TZ0010001";
      } else if (country.equalsIgnoreCase("rwanda")) {
        compcode = "RW0011001";
      }
      this.webDriver.getExecutionLogReporter().info("OFS Intiated");
      String ofsCommand = "FUNDS.TRANSFER,/S/PROCESS,//" + compcode + "," + coreRef;
      this.webDriver.getExecutionLogReporter().info(ofsCommand);
      this.webDriver.getExecutionLogReporter().info("T24 RESPONSE (fetchFT):\n" + ofsCommand);
      String t24Response = sendOFS(ofsCommand, country);
      System.out.println(t24Response);
      this.webDriver.getExecutionLogReporter().info("T24 RESPONSE (fetchFT):\n" + t24Response);
      JSONObject result = transformToJson(t24Response);
      System.out.println(result);
      responseJson.updateValue(result.toString());
      if (result.toString().toLowerCase().contains("missing")) {
        this.webDriver.getExecutionLogReporter()
            .error("T24 fetchFT failed: Record Missing found in JSON response for reference -> " + coreRef);
        return false;
      }
      return true;
    } catch (Exception e) {
      this.webDriver.getExecutionLogReporter().error(e.toString());
      return false;
    }
  }

  @SyncAction(uniqueId = "t24-cib-authorizeFTs", groupName = "T24 Banking Operations", description = "Authorize a submitted Funds Transfer in T24 and store the parsed JSON response", objectTemplate = @ObjectTemplate(name = TechnologyType.GENERIC, description = "This action belongs to GENERIC"), objectRequired = false)
  public boolean authorizeFTs(String paymentType, String coreRef, String country, IArgument responseJson) {
    try {
      String compcode = "KE0010001";
      if (country.equalsIgnoreCase("kenya")) {
        compcode = "KE0010001";
      } else if (country.equalsIgnoreCase("uganda")) {
        compcode = "UG0010001";
      } else if (country.equalsIgnoreCase("tanzania")) {
        compcode = "TZ0010001";
      } else if (country.equalsIgnoreCase("rwanda")) {
        compcode = "RW0011001";
      }
      String cbaID = getT24CbaId(paymentType);
      String ofsCommand = "FUNDS.TRANSFER,/A/PROCESS,//" + compcode + "," + coreRef;
      String t24Response = sendOFS(ofsCommand, country);
      this.webDriver.getExecutionLogReporter().info("T24 RESPONSE (authorizeFTs):\n" + t24Response);
      JSONObject result = transformToJson(t24Response);
      responseJson.updateValue(result.toString());
      if (result.toString().toLowerCase().contains("missing")) {
        this.webDriver.getExecutionLogReporter()
            .error("T24 CBAID failed: Record Missing found in JSON response for reference -> " + coreRef);
        return false;
      }
      return true;
    } catch (Exception e) {
      this.webDriver.getExecutionLogReporter().error(e.toString());
      return false;
    }
  }

  @SyncAction(uniqueId = "t24-cib-releaseFTs", groupName = "T24 Banking Operations", description = "Release a submitted Funds Transfer in T24 and store the parsed JSON response", objectTemplate = @ObjectTemplate(name = TechnologyType.GENERIC, description = "This action belongs to GENERIC"), objectRequired = false)
  public boolean releaseFTs(String coreRef, String country, IArgument responseJson) {
    try {
      String compcode = "KE0010001";
      if (country.equalsIgnoreCase("kenya")) {
        compcode = "KE0010001";
      } else if (country.equalsIgnoreCase("uganda")) {
        compcode = "UG0010001";
      } else if (country.equalsIgnoreCase("tanzania")) {
        compcode = "TZ0010001";
      } else if (country.equalsIgnoreCase("rwanda")) {
        compcode = "RW0011001";
      }
      String ofsCommand = "FUNDS.TRANSFER,/I/PROCESS,//" + compcode + "," + coreRef;
      String t24Response = sendOFS(ofsCommand, country);
      this.webDriver.getExecutionLogReporter().info("T24 RESPONSE (releaseFTs):\n" + t24Response);
      JSONObject result = transformToJson(t24Response);
      responseJson.updateValue(result.toString());
      if (result.toString().toLowerCase().contains("missing")) {
        this.webDriver.getExecutionLogReporter()
            .error("T24 failed: Record Missing found in JSON response for reference -> " + coreRef);
        return false;
      }
      return true;
    } catch (Exception e) {
      this.webDriver.getExecutionLogReporter().error(e.toString());
      return false;
    }
  }

  @SyncAction(uniqueId = "t24-cib-getAccountDetails", groupName = "T24 Banking Operations", description = "Fetch account details from T24 for the given account number and store the parsed JSON response", objectTemplate = @ObjectTemplate(name = TechnologyType.GENERIC, description = "This action belongs to GENERIC"), objectRequired = false)
  public boolean getAccountDetails(String accNo, String country, IArgument responseJson) {
    try {
      String compcode = "KE0010001";
      if (country.equalsIgnoreCase("kenya")) {
        compcode = "KE0010001";
      } else if (country.equalsIgnoreCase("uganda")) {
        compcode = "UG0010001";
      } else if (country.equalsIgnoreCase("tanzania")) {
        compcode = "TZ0010001";
      } else if (country.equalsIgnoreCase("rwanda")) {
        compcode = "RW0011001";
      }
      String ofsCommand = "ACCOUNT,/S/PROCESS,Dsimply/Kenya123/" + compcode + "," + accNo;
      String t24Response = sendOFS(ofsCommand, country);
      this.webDriver.getExecutionLogReporter().info("T24 RESPONSE (getAccountDetails):\n" + t24Response);
      JSONObject result = transformToJson(t24Response);
      System.out.println(result);
      responseJson.updateValue(result.toString());
      if (result.toString().toLowerCase().contains("missing")) {
        this.webDriver.getExecutionLogReporter()
            .error("T24 Get Account failed: Record Missing found in JSON response for Account -> " + accNo);
        return false;
      }
      return true;
    } catch (Exception e) {
      this.webDriver.getExecutionLogReporter().error(e.toString());
      return false;
    }
  }

  @SyncAction(uniqueId = "t24-cib-getT24FieldValue", groupName = "T24 Banking Operations", description = "Extract a specific field value from a T24 JSON response", objectTemplate = @ObjectTemplate(name = TechnologyType.GENERIC, description = "This action belongs to GENERIC"), objectRequired = false)
  public boolean getT24FieldValue(String t24JsonResponse, String fieldName, IArgument fieldValue) {
    try {
      JSONObject response = new JSONObject(t24JsonResponse);
      String extractedValue = null;
      if (response.has(fieldName)) {
        extractedValue = response.get(fieldName).toString();
        this.webDriver.getExecutionLogReporter().info(extractedValue);
      } else if (response.has("details")) {
        JSONObject details = response.getJSONObject("details");
        System.out.println(details);
        if (details.has(fieldName)) {
          extractedValue = details.get(fieldName).toString();
          this.webDriver.getExecutionLogReporter().info(extractedValue);
        }
      }
      if (extractedValue == null) {
        this.webDriver.getExecutionLogReporter().error("Field [" + fieldName + "] not found in T24 response.");
        return false;
      }
      fieldValue.updateValue(extractedValue);
      this.webDriver.getExecutionLogReporter().info("Field [" + fieldName + "] = [" + extractedValue + "]");
      return true;
    } catch (Exception e) {
      this.webDriver.getExecutionLogReporter().error(e.toString());
      return false;
    }
  }

  @SyncAction(uniqueId = "t24-cib-fundAccount", groupName = "T24 Banking Operations", description = "Fund an account by initiating a funds transfer in T24 with an auto-generated TBC transaction ID", objectTemplate = @ObjectTemplate(name = TechnologyType.GENERIC, description = "This action belongs to GENERIC"), objectRequired = false)
  public boolean fundAccount(String currency, String debitAcc, String creditAcc, String creditAmt, String country) {
    try {
      String compcode = "KE0010001";
      if (country.equalsIgnoreCase("kenya")) {
        compcode = "KE0010001";
      } else if (country.equalsIgnoreCase("uganda")) {
        compcode = "UG0010001";
      } else if (country.equalsIgnoreCase("tanzania")) {
        compcode = "TZ0010001";
      } else if (country.equalsIgnoreCase("rwanda")) {
        compcode = "RW0011001";
      }
      String tbcID = "TBC" + String.format("%010d", new Object[] { Long.valueOf((long) (Math.random() * 1.0E10D)) });
      String ofsCommand = "FUNDS.TRANSFER,CIB.NCBA.INP.BULK.INT.ACC/I/PROCESS,Dsimply/Kenya123/" + compcode
          + ",,CIB.CR.NARR:1:1:1=KJHMN,DEBIT.ACCT.NO:1:1:1=" + debitAcc + ",DEBIT.CURRENCY:1:1:1=" + currency
          + ",DEBIT.THEIR.REF:1:1=SalaryBatch,CREDIT.AMOUNT:1:1:1=" + creditAmt + ",REF.TXN.ID:1:1:1=" + tbcID
          + ",CIB.DR.NARR:1:1=" + tbcID + ",CREDIT.CURRENCY:1:1:1=" + currency + ",UNIQ.REF:1:1:1=" + tbcID
          + ",BULK.PARENT.REF:1:1:1=" + tbcID + ",CREDIT.THEIR.REF:1:1=" + tbcID + ",CREDIT.ACCT.NO:1:1:1=" + creditAcc
          + ",FCDB.TXN.CODE:1:=SDMC,TRANSACTION.TYPE:1:=ACSB,COMMISSION.TYPE:1:=CIBBULK";
      String response = sendOFS(ofsCommand, country);
      System.out.println(response);
      this.webDriver.getExecutionLogReporter().info("===== T24 RESPONSE =====\n" + response);
      if (response.toString().toLowerCase().contains("missing")) {
        this.webDriver.getExecutionLogReporter()
            .error("T24 Fund Account failed: Record Missing found in JSON response");
        return false;
      }
      if (response.toString().toLowerCase().contains("-1/NO")) {
        this.webDriver.getExecutionLogReporter().error("T24 Fund Account failed");
        return false;
      }
      return true;
    } catch (Exception e) {
      this.webDriver.getExecutionLogReporter().error(e.toString());
      return false;
    }
  }

  @SyncAction(uniqueId = "extractText", groupName = "Generic", description = "PDF Validation", objectTemplate = @ObjectTemplate(name = TechnologyType.GENERIC, description = "This action belongs to GENERIC"), objectRequired = false)
  public boolean extractText(String pdfPath, IArgument extractedText) {
    try {
      File pdfFile = new File(pdfPath);
      if (!pdfFile.exists()) {
        this.webDriver.getExecutionLogReporter().error("PDF file not found at path: " + pdfPath);
        return false;
      }
      String text = "";
      PDDocument document = PDDocument.load(pdfFile);
      try {
        PDFTextStripper stripper = new PDFTextStripper();
        text = stripper.getText(document);
        if (document != null)
          document.close();
      } catch (Throwable throwable) {
        if (document != null)
          try {
            document.close();
          } catch (Throwable throwable1) {
            throwable.addSuppressed(throwable1);
          }
        throw throwable;
      }
      this.webDriver.getExecutionLogReporter().info("PDF Text Extracted from: " + pdfPath);
      extractedText.updateValue(text.trim());
      return true;
    } catch (Exception e) {
      this.webDriver.getExecutionLogReporter().error("extractText failed: " + e
          .toString());
      return false;
    }
  }

  private static String extractFXReference(String t24Response) {
    try {
      System.out.println("RAW RESPONSE FOR DEBUG:\n" + t24Response);
      String[] lines = t24Response.split("\\r?\\n");
      for (String line : lines) {
        line = line.trim();
        System.out.println("Checking Line: " + line);
        if (line.contains("FX")) {
          String firstPart = line.split(",")[0].trim();
          System.out.println("First Part: " + firstPart);
          String fxRef = firstPart.replaceAll("//.*", "").trim();
          System.out.println("FX Ref Extracted: " + fxRef);
          if (fxRef.matches("^FX\\d+$")) {
            System.out.println("Valid FX Reference: " + fxRef);
            return fxRef;
          }
        }
      }
    } catch (Exception e) {
      e.printStackTrace();
    }
    System.out.println("FX Reference not found in response");
    return null;
  }

  private String formatDate(LocalDate date) {
    return date.format(DateTimeFormatter.ofPattern("yyyyMMdd"));
  }

  private LocalDate addBusinessDays(LocalDate date, int days) {
    LocalDate result = date;
    int added = 0;
    while (added < days) {
      result = result.plusDays(1L);
      if (result.getDayOfWeek() != DayOfWeek.SATURDAY && result
          .getDayOfWeek() != DayOfWeek.SUNDAY)
        added++;
    }
    return result;
  }

  @SyncAction(uniqueId = "t24-cib-createAndAuthorizeFXDeal", groupName = "T24 Banking Operations", description = "Create and Authorize an FX Deal Rate in T24 and store the parsed JSON response", objectTemplate = @ObjectTemplate(name = TechnologyType.GENERIC, description = "This action belongs to GENERIC"), objectRequired = false)
  public boolean createAndAuthorizeFXDeal(String cif, String currencyBought, String amountBought, String currencySold,
      String spotRate, String country, IArgument storefxreferecne) {
    try {
      String compcode = "KE0010001";
      String user = "Tsimply";
      String auth = "Msimply";
      if (country.equalsIgnoreCase("kenya")) {
        compcode = "KE0010001";
      } else if (country.equalsIgnoreCase("uganda")) {
        compcode = "UG0010001";
        user = "andy01";
      } else if (country.equalsIgnoreCase("tanzania")) {
        compcode = "TZ0010001";
      } else if (country.equalsIgnoreCase("rwanda")) {
        compcode = "RW0011001";
        user = "BAHA01";
        auth = "Dsimply";
      }
      LocalDate today = LocalDate.now();
      LocalDate spotDateObj = addBusinessDays(today, 2);
      String dealDate = formatDate(today);
      String spotDate = formatDate(spotDateObj);
      webDriver.getExecutionLogReporter().info("Deal Date: " + dealDate + " | Spot Date: " + spotDate);
      double bought = Double.parseDouble(amountBought);
      double rate = Double.parseDouble(spotRate);
      String amountSold = String.format("%.2f", new Object[] { Double.valueOf(bought * rate) });
      System.out.println("Amount Sold: " + amountSold);
      webDriver.getExecutionLogReporter().info("Using provided AMOUNT.SOLD: " + amountSold);
      String createCommand = "FX,/I/PROCESS," + user + "//" + compcode
          + ",,-1,DEAL.TYPE:1:1=SP,TRANSACTION.TYPE:1:1=SP,COUNTERPARTY:1:1=" + cif
          + ",DEALER.DESK:1:1=00,CURRENCY.MARKET:1:1=1,CURRENCY.BOUGHT:1:1=" + currencyBought + ",AMOUNT.BOUGHT:1:1="
          + amountBought + ",VALUE.DATE.BUY:1:1=" + spotDate + ",CURRENCY.SOLD:1:1=" + currencySold
          + ",AMOUNT.SOLD:1:1=" + amountSold + ",VALUE.DATE.SELL:1:1=" + spotDate + ",SPOT.RATE:1:1=" + spotRate
          + ",POSITION.TYPE.BUY:1:1=TR,POSITION.TYPE.SELL:1:1=TR,DEAL.DATE:1:1=" + dealDate + ",SPOT.DATE:1:1="
          + spotDate + ",CATEGORY.CODE:1:1=20010,ACCOUNT.OFFICER:1:1=5262,DEL.DATE.BUY:1:1=" + spotDate
          + ",DEL.AMOUNT.BUY:1:1=" + amountBought + ",DEL.DATE.SELL:1:1=" + spotDate + ",DEL.AMOUNT.SELL:1:1="
          + amountSold + ",FX.BALANCE:1:1=" + amountSold + ",BUY.AMT.BAL:1:1=" + amountBought + ",SELL.AMT.BAL:1:1="
          + amountSold;
      webDriver.getExecutionLogReporter().info("Create OFS Command: " + createCommand);
      String createResponse = sendOFS(createCommand, country);
      if (createResponse.contains("NO SETTLEMENT INSTRUCTIONS")) {
        createCommand = "FX,/I/PROCESS," + user + "//" + compcode
            + ",,-1,DEAL.TYPE:1:1=SP,TRANSACTION.TYPE:1:1=SP,COUNTERPARTY:1:1=" + cif
            + ",DEALER.DESK:1:1=00,CURRENCY.MARKET:1:1=1,CURRENCY.BOUGHT:1:1=" + currencyBought + ",AMOUNT.BOUGHT:1:1="
            + amountBought + ",VALUE.DATE.BUY:1:1=" + spotDate + ",CURRENCY.SOLD:1:1=" + currencySold
            + ",AMOUNT.SOLD:1:1=" + amountSold + ",VALUE.DATE.SELL:1:1=" + spotDate + ",SPOT.RATE:1:1=" + spotRate
            + ",POSITION.TYPE.BUY:1:1=TR,POSITION.TYPE.SELL:1:1=TR,DEAL.DATE:1:1=" + dealDate + ",SPOT.DATE:1:1="
            + spotDate + ",CATEGORY.CODE:1:1=20010,ACCOUNT.OFFICER:1:1=5262,DEL.DATE.BUY:1:1=" + spotDate
            + ",DEL.AMOUNT.BUY:1:1=" + amountBought + ",DEL.DATE.SELL:1:1=" + spotDate + ",DEL.AMOUNT.SELL:1:1="
            + amountSold + ",FX.BALANCE:1:1=" + amountSold + ",BUY.AMT.BAL:1:1=" + amountBought
            + ",CPARTY.CORR.NO:1:1=999999,SELL.AMT.BAL:1:1=" + amountSold;
        webDriver.getExecutionLogReporter().info("Creates New OFS Command: " + createCommand);
        createResponse = sendOFS(createCommand, country);
      }
      webDriver.getExecutionLogReporter().info("T24 CREATE RESPONSE:\n" + createResponse);
      String fxReference = extractFXReference(createResponse);
      if (fxReference == null || fxReference.isEmpty()) {
        webDriver.getExecutionLogReporter().error("FX Reference not found in Create response");
        return false;
      }
      webDriver.getExecutionLogReporter().info("FX Reference Extracted: " + fxReference);
      String authorizeCommand = "FX,/A/PROCESS," + auth + "/Kenya123/" + compcode + "," + fxReference;
      webDriver.getExecutionLogReporter().info("Authorize OFS Command: " + authorizeCommand);
      Thread.sleep(1000L);
      String authorizeResponse = sendOFS(authorizeCommand, country);
      webDriver.getExecutionLogReporter().info("T24 AUTHORIZE RESPONSE:\n" + authorizeResponse);
      if (authorizeResponse == null || authorizeResponse.isEmpty()) {
        webDriver.getExecutionLogReporter().error("Empty response from T24 Authorization");
        return false;
      }
      if (authorizeResponse.toLowerCase().contains("missing")) {
        webDriver.getExecutionLogReporter().error("FX Authorization Failed: Record Missing for -> " + fxReference);
        return false;
      }
      if (authorizeResponse.contains("AUTHORISER")) {
        webDriver.getExecutionLogReporter().info("FX Deal LIVE after Authorization Reference: " + fxReference);
      } else if (authorizeResponse.contains("RECORD.STATUS:1:1=INAU")) {
        webDriver.getExecutionLogReporter().error("FX Deal still INAU - Authorization Failed");
        return false;
      }
      storefxreferecne.updateValue(fxReference);
      webDriver.getExecutionLogReporter().info("FX Deal Authorized Successfully. Reference: " + fxReference);
      return true;
    } catch (Exception e) {
      webDriver.getExecutionLogReporter().error(e.toString());
      return false;
    }
  }

  @SyncAction(uniqueId = "verify-sort-order", groupName = "Generic", description = "Verify Ascending or Descending sort order of web elements", objectTemplate = @ObjectTemplate(name = TechnologyType.WEB, description = "This action belongs to WEB"), objectRequired = true)
  public boolean verifySortOrder(String sortOrder) {
    try {
      String xpath = getObjectProperty("Xpath");
      if (xpath == null || xpath.isEmpty()) {
        this.webDriver.getExecutionLogReporter().error("XPath is null or empty");
        return false;
      }
      this.webDriver.getExecutionLogReporter().info("XPath: " + xpath + " | Sort Order: " + sortOrder);
      int elementCount = this.webDriver.findElements(FindBy.xpath(xpath)).size();
      if (elementCount == 0) {
        this.webDriver.getExecutionLogReporter().error("No elements found for XPath: " + xpath);
        return false;
      }
      this.webDriver.getExecutionLogReporter().info("Total Elements Found: " + elementCount);
      List<String> actualList = new ArrayList<>();
      for (int i = 1; i <= elementCount; i++) {
        String elementXpath = "(" + xpath + ")[" + i + "]";
        String text = this.webDriver.findElement(FindBy.xpath(elementXpath)).getText().toLowerCase().trim();
        actualList.add(text);
      }
      this.webDriver.getExecutionLogReporter().info("Actual List: " + actualList);
      List<String> sortedList = new ArrayList<>(actualList);
      Collections.sort(sortedList);
      if (sortOrder.equalsIgnoreCase("DESC")) {
        Collections.reverse(sortedList);
        this.webDriver.getExecutionLogReporter().info("Expected Descending List: " + sortedList);
      } else {
        this.webDriver.getExecutionLogReporter().info("Expected Ascending List: " + sortedList);
      }
      boolean isSorted = actualList.equals(sortedList);
      if (isSorted) {
        this.webDriver.getExecutionLogReporter().info("VALIDATION PASSED : List is sorted in " + sortOrder

            .toUpperCase() + " order");
        return true;
      }
      this.webDriver.getExecutionLogReporter().error("List is NOT sorted in " + sortOrder

          .toUpperCase() + " order\nActual List  : " + actualList + "\nExpected List: " + sortedList);
      return false;
    } catch (Exception e) {
      this.webDriver.getExecutionLogReporter().error("verifySortOrder failed: " + e
          .toString());
      return false;
    }
  }

  @SyncAction(uniqueId = "web-getDownloadPath", groupName = "Generic", description = "Get download path", objectTemplate = @ObjectTemplate(name = TechnologyType.WEB, description = "This action belongs to WEB"), objectRequired = false)
  public boolean getDownloadPath(IArgument downloadPath) {

    try {

      // String os = System.getProperty("os.name").toLowerCase();
      // webDriver.getExecutionLogReporter().info("System Property " + os);

      String basePath;

      if (webDriver.getExecutionMode() == ExecutionMode.CLOUD) {

        String userHome = System.getProperty("user.home");
        String OS = System.getProperty("os.name").toLowerCase();
        basePath = Paths.get(userHome, "Downloads").toString();
        webDriver.getExecutionLogReporter().info("System Property " + OS);

      } else {

        // Local → Use configured path
        basePath = webDriver.getConfiguration().DOWNLOAD_PATH();

        if (basePath == null || basePath.isBlank()) {
          webDriver.getExecutionLogReporter()
              .error("Download path is not configured for local execution");
          return false;
        }

        webDriver.getExecutionLogReporter()
            .info("Local detected. Using configured download path: " + basePath);

      }

      Path finalPath = Paths.get(basePath);

      if (!Files.exists(finalPath)) {
        webDriver.getExecutionLogReporter()
            .info("Download directory does not exist. Creating: " + finalPath);
        Files.createDirectories(finalPath);
      }

      downloadPath.updateValue(finalPath.toString());

      webDriver.getExecutionLogReporter().info("Download path resolved to: " + finalPath);

      return true;

    } catch (Exception e) {

      webDriver.getExecutionLogReporter()
          .error("Exception in getDownloadPath: " + e.getMessage());

      return false;
    }
  }

  @SyncAction(uniqueId = "get-row-count", groupName = "Generic", objectTemplate = @ObjectTemplate(name = TechnologyType.WEB, description = "This action is used to get the iteration row using unique field"), objectRequired = false)
  public boolean getRowCount(String filePath, IArgument runtime) {
    int rowCount = 0;
    try {
      FileInputStream fis = new FileInputStream(new File(filePath));
      try {
        XSSFWorkbook xSSFWorkbook = new XSSFWorkbook(fis);
        try {
          Sheet sheet = xSSFWorkbook.getSheetAt(0);
          rowCount = sheet.getPhysicalNumberOfRows();
          xSSFWorkbook.close();
        } catch (Throwable throwable) {
          try {
            xSSFWorkbook.close();
          } catch (Throwable throwable1) {
            throwable.addSuppressed(throwable1);
          }
          throw throwable;
        }
        fis.close();
      } catch (Throwable throwable) {
        try {
          fis.close();
        } catch (Throwable throwable1) {
          throwable.addSuppressed(throwable1);
        }
        throw throwable;
      }
    } catch (IOException e) {
      e.printStackTrace();
      return false;
    }
    runtime.updateValue("" + rowCount);
    return true;
  }

  @SyncAction(uniqueId = "unzip-get-folder", groupName = "Generic", objectTemplate = @ObjectTemplate(name = TechnologyType.WEB, description = "Unzip a folder and get file path"), objectRequired = false)
  public boolean unzipAndGetFolder(String zipFilePath, IArgument runtime) throws IOException {
    String userHome = System.getProperty("user.home");
    Path downloadsDir = Paths.get(userHome, new String[] { "Downloads" });
    if (!Files.exists(downloadsDir, new java.nio.file.LinkOption[0]))
      Files.createDirectories(downloadsDir, (FileAttribute<?>[]) new FileAttribute[0]);
    Path destDir = downloadsDir.resolve("unzipped_" + UUID.randomUUID());
    Files.createDirectories(destDir, (FileAttribute<?>[]) new FileAttribute[0]);
    ZipInputStream zis = new ZipInputStream(new FileInputStream(zipFilePath));
    try {
      ZipEntry entry;
      while ((entry = zis.getNextEntry()) != null) {
        Path newPath = resolvePath(destDir, entry.getName());
        if (entry.isDirectory()) {
          Files.createDirectories(newPath, (FileAttribute<?>[]) new FileAttribute[0]);
          continue;
        }
        Files.createDirectories(newPath.getParent(), (FileAttribute<?>[]) new FileAttribute[0]);
        OutputStream os = Files.newOutputStream(newPath, new OpenOption[0]);
        try {
          byte[] buffer = new byte[1024];
          int len;
          while ((len = zis.read(buffer)) > 0)
            os.write(buffer, 0, len);
          if (os != null)
            os.close();
        } catch (Throwable throwable) {
          if (os != null)
            try {
              os.close();
            } catch (Throwable throwable1) {
              throwable.addSuppressed(throwable1);
            }
          throw throwable;
        }
      }
      zis.close();
    } catch (Throwable throwable) {
      try {
        zis.close();
      } catch (Throwable throwable1) {
        throwable.addSuppressed(throwable1);
      }
      throw throwable;
    }
    String path = destDir.toAbsolutePath().toString();
    String fixedPath = path.replace("\\", "\\\\");
    runtime.updateValue(fixedPath);
    return true;
  }

  @SyncAction(uniqueId = "find-file-substring", groupName = "Generic", objectTemplate = @ObjectTemplate(name = TechnologyType.WEB, description = "This action is used to get the file path using substring"), objectRequired = false)
  public boolean findFileBySubstring(String rootFolderPath, String substring, IArgument runtime) {
    File root = new File(rootFolderPath);
    if (!root.exists() || !root.isDirectory()) {
      this.webDriver.getExecutionLogReporter().error("Invalid root folder: " + rootFolderPath);
      System.out.println("Invalid root folder: " + rootFolderPath);
      return false;
    }
    runtime.updateValue(searchFolder(root, substring));
    return true;
  }

  private String searchFolder(File folder, String substring) {
    File[] files = folder.listFiles();
    if (files == null)
      return null;
    for (File f : files) {
      if (f.isDirectory()) {
        String result = searchFolder(f, substring);
        if (result != null)
          return result;
      } else if (f.getName().contains(substring)) {
        return f.getAbsolutePath();
      }
    }
    return null;
  }

  @SyncAction(uniqueId = "validate-text-from-pdf", groupName = "Generic", description = "PDF Validation", objectTemplate = @ObjectTemplate(name = TechnologyType.GENERIC, description = "This action is used to check if a text exists in PDF"), objectRequired = false)
  public boolean validatetextFromPDF(String pdfPath, String textInpdf) {
    try {
      File pdfFile = new File(pdfPath);
      if (!pdfFile.exists()) {
        this.webDriver.getExecutionLogReporter().error("PDF file not found at path: " + pdfPath);
        return false;
      }
      String text = "";
      PDDocument document = PDDocument.load(pdfFile);
      try {
        PDFTextStripper stripper = new PDFTextStripper();
        text = stripper.getText(document);
        if (document != null)
          document.close();
      } catch (Throwable throwable) {
        if (document != null)
          try {
            document.close();
          } catch (Throwable throwable1) {
            throwable.addSuppressed(throwable1);
          }
        throw throwable;
      }
      this.webDriver.getExecutionLogReporter()
          .info("PDF Text Extracted from: " + pdfPath + "\n Text in PDF:" + textInpdf);
      return text.contains(textInpdf);
    } catch (Exception e) {
      this.webDriver.getExecutionLogReporter().error("extractText failed: " + e
          .toString());
      return false;
    }
  }

  @SyncAction(uniqueId = "validate-value-from-json", groupName = "Generic", description = "", objectTemplate = @ObjectTemplate(name = TechnologyType.GENERIC, description = "This action is used to check if json key matches value"), objectRequired = false)
  public boolean validateKeyValue(String t24JsonResponse, String fieldName, String fieldValue) {
    try {
      JSONObject response = new JSONObject(t24JsonResponse);
      Object extractedValue = null;
      if (response.has(fieldName)) {
        extractedValue = response.get(fieldName);
      } else if (response.has("details")) {
        JSONObject details = response.getJSONObject("details");
        if (details.has(fieldName))
          extractedValue = details.get(fieldName);
      }
      if (extractedValue == null) {
        this.webDriver.getExecutionLogReporter().error("Field [" + fieldName + "] not found in T24 response.");
        return false;
      }
      boolean isMatch = fieldValue.equals(extractedValue.toString());
      this.webDriver.getExecutionLogReporter()
          .info("Field [" + fieldName + "] expected [" + fieldValue + "] actual [" + extractedValue + "]");
      if (!isMatch)
        this.webDriver.getExecutionLogReporter().error(
            "Mismatch for field [" + fieldName + "]: expected [" + fieldValue + "] but found [" + extractedValue + "]");
      return isMatch;
    } catch (Exception e) {
      this.webDriver.getExecutionLogReporter().error("Exception while validating key: " + e.getMessage(), e);
      return false;
    }
  }

  @SyncAction(uniqueId = "get-count-of-elements", groupName = "Generic", description = "Get Count Of Elements", objectTemplate = @ObjectTemplate(name = TechnologyType.GENERIC, description = "Get Count Of Elements"), objectRequired = false)
  public boolean getCountOfElements(String xpath, IArgument runtime) {
    try {
      int size = this.webDriver.findElements(FindBy.xpath(xpath)).size();
      runtime.updateValue("" + size);
      return true;
    } catch (Exception e) {
      return false;
    }
  }

  @SyncAction(uniqueId = "Validate-key-exists", groupName = "Generic", objectTemplate = @ObjectTemplate(name = TechnologyType.WEB, description = "Checks if the key exists in json string"), objectRequired = false)
  public boolean validateKeyExists(String t24JsonResponse, String fieldName) {
    try {
      JSONObject response = new JSONObject(t24JsonResponse);
      boolean keyExists = false;
      if (response.has(fieldName)) {
        keyExists = true;
      } else if (response.has("details")) {
        JSONObject details = response.getJSONObject("details");
        if (details.has(fieldName))
          keyExists = true;
      }
      if (keyExists) {
        this.webDriver.getExecutionLogReporter().info("Field [" + fieldName + "] exists in T24 response.");
      } else {
        this.webDriver.getExecutionLogReporter().error("Field [" + fieldName + "] NOT found in T24 response.");
      }
      return keyExists;
    } catch (Exception e) {
      this.webDriver.getExecutionLogReporter().error("Exception while checking key existence: " + e
          .getMessage(), e);
      return false;
    }
  }

  private Path resolvePath(Path destDir, String entryName) throws IOException {
    Path resolvedPath = destDir.resolve(entryName).normalize();
    if (!resolvedPath.startsWith(destDir)) {
      this.webDriver.getExecutionLogReporter().error("Invalid ZIP entry: " + entryName);
      throw new IOException("Invalid ZIP entry: " + entryName);
    }
    return resolvedPath;
  }

  private void init() {
    this.dataMap = (Map) new HashMap<>();
    this.dataMap.put("BACF2CIBULK", new Object[] { "103.5", "90", "13.5" });
    this.dataMap.put("BACFDCIBULK", new Object[] { "57.5", "50", "7.5" });
    this.dataMap.put("BOTGSCIBULK", new Object[] { "33.87", "30", "3.87" });
  }

  private static GraphServiceClient<Request> graphClient;

  public boolean comparePDFs(String file1, String file2) {
    try {
      PDDocument doc1 = PDDocument.load(new File(file1));
      PDDocument doc2 = PDDocument.load(new File(file2));

      PDFTextStripper stripper = new PDFTextStripper();

      String text1 = stripper.getText(doc1);
      String text2 = stripper.getText(doc2);

      doc1.close();
      doc2.close();

      if (text1.equals(text2)) {
        webDriver.getExecutionLogReporter().info("PDFs are identical ✅");
        // System.out.println("PDFs are identical ✅");
        return true;
      } else {
        // System.out.println();
        webDriver.getExecutionLogReporter().info("PDFs are different ❌");
        // Print difference (basic)
        printDifferences(text1, text2);

        return false;
      }

    } catch (IOException e) {
      e.printStackTrace();
      return false;
    }
  }

  private static void printDifferences(String text1, String text2) {
    String[] lines1 = text1.split("\\r?\\n");
    String[] lines2 = text2.split("\\r?\\n");

    int max = Math.max(lines1.length, lines2.length);

    for (int i = 0; i < max; i++) {
      String l1 = i < lines1.length ? lines1[i] : "";
      String l2 = i < lines2.length ? lines2[i] : "";

      if (!l1.equals(l2)) {
        System.out.println("Difference at line " + (i + 1));
        System.out.println("File1: " + l1);
        System.out.println("File2: " + l2);
        System.out.println("--------------------------------");
      }
    }
  }

  @SyncAction(uniqueId = "Compare pdf", groupName = "Generic", objectTemplate = @ObjectTemplate(name = TechnologyType.GENERIC, description = "This action compares pdfs"), objectRequired = false)
  public boolean comparePdfFiles(String pdf1path, String pdf2path) {
    boolean result = comparePDFs(pdf1path, pdf2path);
    if (result) {

      return true;

    } else
      return false;
  }

    // ✅ SINGLE METHOD (All logic inside)
    public String executeAndGetFilePath(
            String clientId,
            String tenantId,
            String clientSecret,
            String userId,
            String fromEmail,
            String attachmentName
    ) throws Exception {
 
        // 🔹 Init Graph
        var credential = new ClientSecretCredentialBuilder()
                .clientId(clientId)
                .tenantId(tenantId)
                .clientSecret(clientSecret)
                .build();
 
        var authProvider = new TokenCredentialAuthProvider(
                List.of("https://graph.microsoft.com/.default"), credential);
 
        graphClient = GraphServiceClient.builder()
                .authenticationProvider(authProvider)
                .buildClient();
 
        System.out.println("✅ Graph Client Initialized");
 
        // 🔹 Setup download folder
        Path downloadDir = Paths.get(System.getProperty("user.dir"), "downloads");
 
        if (!Files.exists(downloadDir)) {
            Files.createDirectories(downloadDir);
        }
 
        // 🔥 CLEAN OLD FILES
        Files.list(downloadDir).forEach(path -> {
            try {
                Files.delete(path);
                System.out.println("🗑️ Deleted: " + path.getFileName());
            } catch (Exception e) {
                System.out.println("⚠️ Failed to delete: " + path.getFileName());
            }
        });
 
        // 🔹 Fetch emails
        var messages = graphClient.users(userId)
                .mailFolders("inbox")
                .messages()
                .buildRequest()
                .top(500)
                .select("id,subject,receivedDateTime,from,hasAttachments")
                .orderBy("receivedDateTime desc")
                .get()
                .getCurrentPage();
 
        for (Message msg : messages) {
 
            String actualSender = (msg.from != null && msg.from.emailAddress != null)
                    ? msg.from.emailAddress.address.toLowerCase()
                    : "";
 
            System.out.println("👉 Checking Email From: " + actualSender);
 
            boolean match = actualSender.contains(fromEmail)
                    && msg.hasAttachments != null
                    && msg.hasAttachments;
 
            if (match) {
 
                System.out.println("✅ Email matched. Downloading...");
 
                var attachments = graphClient
                        .users(userId)
                        .messages(msg.id)
                        .attachments()
                        .buildRequest()
                        .get()
                        .getCurrentPage();
 
                for (Attachment attachment : attachments) {
 
                    if (attachment instanceof FileAttachment) {
 
                        FileAttachment fileAttachment = (FileAttachment) attachment;
                        String fileName = fileAttachment.name;
 
                        boolean isMatch = attachmentName == null
                                || fileName.toLowerCase().contains(attachmentName.toLowerCase());
 
                        if (isMatch) {
 
                            byte[] fileBytes = fileAttachment.contentBytes;
 
                            Path filePath = downloadDir.resolve(fileName);
 
                            Files.write(filePath, fileBytes);
                            webDriver.getExecutionLogReporter().info("✅ Downloaded: " + filePath.toAbsolutePath());
                            //System.out.println("✅ Downloaded: " + filePath.toAbsolutePath());
 
                            return filePath.toAbsolutePath().toString(); // 🔥 RETURN PATH
                        }
                    }
                }
            }
        }
 
        throw new RuntimeException("❌ No matching email/attachment found!");
    }
    @SyncAction(uniqueId = "Download file from outlook", groupName = "Generic", objectTemplate = @ObjectTemplate(name = TechnologyType.GENERIC, description = "This action compares pdfs"), objectRequired = false)
    public boolean downloadFileFromOutlook(String clientId ,String tenantId ,String clientSecret ,String userId ,String fromEmail ,String attachmentName,IArgument downloadedPath) {
        try {
            String filePath = executeAndGetFilePath(
                clientId,
                tenantId,
                clientSecret,
                userId,
                fromEmail,
                attachmentName
        );
        downloadedPath.updateValue(filePath);
        System.out.println("📁 Final File Path: " + filePath);
        return true;
 
    }catch(Exception e){
        webDriver.getExecutionLogReporter().error("Something went wrong while downloading file from Outlook. "+e.getMessage());
         return false;
 
 
        }
 
        }
  // Read OTP
  // private static GraphServiceClient<Request> graphClient;

  // ✅ Read latest OTP from Outlook mail body (NO attachment required)
  public static String readLatestOTP(
      String clientId,
      String tenantId,
      String clientSecret,
      String userId,
      String fromEmail,
      String subjectKeyword) throws Exception {

    // 🔹 Initialize Graph Client
    var credential = new ClientSecretCredentialBuilder()
        .clientId(clientId)
        .tenantId(tenantId)
        .clientSecret(clientSecret)
        .build();

    var authProvider = new TokenCredentialAuthProvider(
        List.of("https://graph.microsoft.com/.default"),
        credential);

    graphClient = GraphServiceClient.builder()
        .authenticationProvider(authProvider)
        .buildClient();

    System.out.println("✅ Graph Client Initialized");

    // 🔹 Fetch latest emails from Inbox
    var messages = graphClient.users(userId)
        .mailFolders("inbox")
        .messages()
        .buildRequest()
        .top(500)
        .select("id,subject,body,receivedDateTime,from")
        .orderBy("receivedDateTime desc")
        .get()
        .getCurrentPage();

    for (Message msg : messages) {

      String actualSender = (msg.from != null && msg.from.emailAddress != null)
          ? msg.from.emailAddress.address.toLowerCase()
          : "";

      String subject = msg.subject != null
          ? msg.subject.toLowerCase()
          : "";

      System.out.println("👉 Checking Mail From: " + actualSender);
      System.out.println("👉 Subject: " + subject);

      boolean senderMatch = actualSender.contains(fromEmail.toLowerCase());
      boolean subjectMatch = subjectKeyword == null
          || subject.contains(subjectKeyword.toLowerCase());

      if (senderMatch && subjectMatch) {

        System.out.println("✅ Matching OTP mail found");

        String bodyContent = (msg.body != null && msg.body.content != null)
            ? msg.body.content
            : "";

        System.out.println("📩 Mail Body:");
        System.out.println(bodyContent);

        // 🔥 OTP Regex (supports 4 to 8 digit OTP)
        Pattern pattern = Pattern.compile("\\b\\d{4,8}\\b");
        Matcher matcher = pattern.matcher(bodyContent);

        if (matcher.find()) {
          String otp = matcher.group();

          System.out.println("✅ OTP Found: " + otp);

          return otp;
        }
      }
    }

    throw new RuntimeException("❌ OTP mail not found or OTP not present!");
  }

  @SyncAction(uniqueId = "Read OTP from outlook", groupName = "Generic", objectTemplate = @ObjectTemplate(name = TechnologyType.GENERIC, description = "This action reads OTP from outlook"), objectRequired = false)
  public boolean readOTPFromOutlook(String clientId, String tenantId, String clientSecret, String userId,
      String fromEmail, String subjectKeyword, IArgument OtpFromOutlook) {

    try {
      String otp = readLatestOTP(
          clientId,
          tenantId,
          clientSecret,
          userId,
          fromEmail,
          subjectKeyword);

      OtpFromOutlook.updateValue(otp);
      webDriver.getExecutionLogReporter().info("OTP fetched successfully " + otp);
      return true;
      // System.out.println("📁 Final File Path: " + filePath);
    } catch (Exception e) {
      webDriver.getExecutionLogReporter().error(
          "Something went wrong while reading the OTP kindly check credentials and others details. " + e.getMessage());
      return false;
    }
  }

  @SyncAction(uniqueId = "ui-color-validation-colorValidationText", groupName = "UI Color Validations", description = "Validates the CSS color property of a web element by converting RGB/RGBA to HEX and comparing it with the expected HEX color input", objectTemplate = @ObjectTemplate(name = TechnologyType.GENERIC, description = "This action belongs to GENERIC"), objectRequired = true)
  public boolean colorValidationText(String input) {
    try {
      String a = getObjectProperty("xpath");
      WebElement element = (WebElement) this.webDriver.findElement(FindBy.xpath(a));
      String actualRgb = element.getCssValue("color");
      String actualHex = Color.fromString(actualRgb).asHex();
      this.webDriver.getExecutionLogReporter().info("Actual colour of the Web Element (HEX): " + actualHex);
      if (actualHex.equalsIgnoreCase(input)) {
        this.webDriver.getExecutionLogReporter()
            .info("Colour validation PASSED Actual: " + actualHex + " | Expected: " + input);
        return true;
      }
      this.webDriver.getExecutionLogReporter()
          .error("Colour validation FAILED Actual: " + actualHex + " | Expected: " + input);
      return false;
    } catch (Exception e) {
      this.webDriver.getExecutionLogReporter().error("Exception in colorValidationText: " + e.getMessage());
      return false;
    }
  }

  public Object[] getValues(String key) {
    if (dataMap == null) {
      init(); // lazy init
    }
    return dataMap.getOrDefault(key, new Object[] { "Unknown", 0 });
  }

  @SyncAction(uniqueId = "get-charges", groupName = "Generic", objectTemplate = @ObjectTemplate(name = TechnologyType.WEB, description = "This action is used to fetch the charges using commision code"), objectRequired = false)
  public boolean getCharges(String commcode, IArgument totalcharge, IArgument commision, IArgument tax) {
    try {
      Object[] result = getValues(commcode);
      totalcharge.updateValue(result[0].toString());
      commision.updateValue(result[1].toString());
      tax.updateValue(result[2].toString());
      return true;
    } catch (Exception e) {
      // TODO: handle exception
      return false;
    }
  }

  @SyncAction(uniqueId = "format-one-decimal", groupName = "Generic", objectTemplate = @ObjectTemplate(name = TechnologyType.WEB, description = "This action is format to one decimal"), objectRequired = false)
  public boolean formatOneDecimal(String value, IArgument formatted) {
    try {
      BigDecimal bd = new BigDecimal(value);
      bd = bd.stripTrailingZeros();
      formatted.updateValue(bd.toPlainString());
      return true;
    } catch (Exception e) {
      // TODO: handle exception
      return false;
    }

  }
}
